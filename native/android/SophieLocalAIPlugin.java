package com.sophie.hiluxsurf;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(name = "SophieLocalAI")
public class SophieLocalAIPlugin extends Plugin {
    private static final String MODEL_FILE = "Qwen2.5-0.5B-Instruct-Q4_K_M.gguf";
    private static final String MODEL_URL =
        "https://huggingface.co/bartowski/Qwen2.5-0.5B-Instruct-GGUF/resolve/main/" +
        MODEL_FILE + "?download=true";
    private static final long MIN_MODEL_BYTES = 300_000_000L;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private File modelFile() {
        File directory = new File(getContext().getFilesDir(), "models");
        if (!directory.exists()) directory.mkdirs();
        return new File(directory, MODEL_FILE);
    }

    @PluginMethod
    public void getStatus(PluginCall call) {
        // JNI status checks share a native mutex with model loading and inference.
        // Run this off the Android UI thread so a busy model cannot freeze the app.
        worker.execute(() -> {
            try {
                File file = modelFile();
                JSObject result = new JSObject();
                result.put("downloaded", file.isFile() && file.length() >= MIN_MODEL_BYTES);
                result.put("loaded", SophieLlama.isLoaded());
                result.put("sizeBytes", file.isFile() ? file.length() : 0);
                result.put("modelName", MODEL_FILE);
                call.resolve(result);
            } catch (Throwable error) {
                call.reject("Could not check the offline model status: " + error.getMessage());
            }
        });
    }

    @PluginMethod
    public void downloadModel(PluginCall call) {
        worker.execute(() -> {
            File target = modelFile();
            File partial = new File(target.getParentFile(), MODEL_FILE + ".part");
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(MODEL_URL).openConnection();
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(60000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", "Sophie-Offline-CoPilot/1.0");
                connection.connect();

                int status = connection.getResponseCode();
                if (status < 200 || status >= 300) {
                    throw new IllegalStateException("Model download returned HTTP " + status);
                }

                long total = connection.getContentLengthLong();
                long received = 0;
                byte[] buffer = new byte[64 * 1024];

                try (InputStream input = connection.getInputStream();
                     FileOutputStream output = new FileOutputStream(partial)) {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        received += count;
                        output.write(buffer, 0, count);
                        JSObject progress = new JSObject();
                        progress.put("downloadedBytes", received);
                        progress.put("totalBytes", total);
                        progress.put("percent", total > 0 ? Math.min(100, (int) (received * 100 / total)) : -1);
                        notifyListeners("downloadProgress", progress);
                    }
                    output.getFD().sync();
                }

                if (received < MIN_MODEL_BYTES || (total > 0 && received != total)) {
                    throw new IllegalStateException("Downloaded model file is incomplete (" + received + " bytes)");
                }
                if (target.exists() && !target.delete()) {
                    throw new IllegalStateException("Could not replace the old model file");
                }
                if (!partial.renameTo(target)) {
                    throw new IllegalStateException("Could not save the model into app storage");
                }

                JSObject result = new JSObject();
                result.put("downloaded", true);
                result.put("sizeBytes", target.length());
                result.put("modelName", MODEL_FILE);
                call.resolve(result);
            } catch (Exception error) {
                if (partial.exists()) partial.delete();
                call.reject("Offline model download failed: " + error.getMessage(), error);
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    @PluginMethod
    public void loadModel(PluginCall call) {
        worker.execute(() -> {
            File file = modelFile();
            if (!file.isFile() || file.length() < MIN_MODEL_BYTES) {
                call.reject("The offline model has not been downloaded yet.");
                return;
            }
            try {
                boolean loaded = SophieLlama.loadModel(file.getAbsolutePath());
                if (!loaded) {
                    call.reject("Sophie could not load the model. The phone may be short of memory.");
                    return;
                }
                JSObject result = new JSObject();
                result.put("loaded", true);
                result.put("modelName", MODEL_FILE);
                call.resolve(result);
            } catch (Throwable error) {
                call.reject("Could not load the offline model: " + error.getMessage());
            }
        });
    }

    @PluginMethod
    public void generate(PluginCall call) {
        String prompt = call.getString("prompt", "");
        String systemPrompt = call.getString("systemPrompt", "");
        int maxTokens = call.getInt("maxTokens", 160);
        if (prompt == null || prompt.trim().isEmpty()) {
            call.reject("Please enter a message for Sophie.");
            return;
        }

        worker.execute(() -> {
            try {
                if (!SophieLlama.isLoaded()) {
                    call.reject("Sophie’s offline brain is not loaded yet.");
                    return;
                }
                String response = SophieLlama.generate(systemPrompt, prompt, Math.max(32, Math.min(220, maxTokens)));
                if (response == null || response.trim().isEmpty()) {
                    call.reject("The offline model did not return a response.");
                    return;
                }
                JSObject result = new JSObject();
                result.put("text", response.trim());
                call.resolve(result);
            } catch (Throwable error) {
                call.reject("Offline response failed: " + error.getMessage());
            }
        });
    }
}
