package com.sophie.hiluxsurf.preview;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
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

    // Export the large offline model to a user-selected file so it survives an app
    // replacement or uninstall. The Storage Access Framework owns the destination.
    @PluginMethod
    public void exportModel(PluginCall call) {
        File source = modelFile();
        if (!source.isFile() || source.length() < MIN_MODEL_BYTES) {
            call.reject("There is no complete offline model to back up.");
            return;
        }
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/octet-stream");
        intent.putExtra(Intent.EXTRA_TITLE, MODEL_FILE);
        startActivityForResult(call, intent, "handleModelExport");
    }

    @ActivityCallback
    private void handleModelExport(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("Model backup was cancelled.");
            return;
        }
        Uri destination = result.getData().getData();
        worker.execute(() -> {
            File source = modelFile();
            try (InputStream input = new java.io.FileInputStream(source);
                 OutputStream output = getContext().getContentResolver().openOutputStream(destination, "w")) {
                if (output == null) throw new IllegalStateException("Could not open the selected backup location.");
                byte[] buffer = new byte[64 * 1024];
                int count;
                long copied = 0;
                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                    copied += count;
                }
                output.flush();
                if (copied != source.length() || copied < MIN_MODEL_BYTES) {
                    throw new IllegalStateException("Backup size check failed.");
                }
                JSObject response = new JSObject();
                response.put("backedUp", true);
                response.put("sizeBytes", copied);
                call.resolve(response);
            } catch (Exception error) {
                call.reject("Could not back up Sophie's offline brain: " + error.getMessage(), error);
            }
        });
    }

    // Restore a previously exported model into app-private storage. A .part file
    // is verified before replacing anything, so an interrupted import is harmless.
    @PluginMethod
    public void importModel(PluginCall call) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(call, intent, "handleModelImport");
    }

    @ActivityCallback
    private void handleModelImport(PluginCall call, ActivityResult result) {
        if (call == null) return;
        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || result.getData().getData() == null) {
            call.reject("Model restore was cancelled.");
            return;
        }
        Uri sourceUri = result.getData().getData();
        worker.execute(() -> {
            File target = modelFile();
            File partial = new File(target.getParentFile(), MODEL_FILE + ".restore");
            try {
                if (SophieLlama.isLoaded()) SophieLlama.unloadModel();
                long copied = 0;
                byte[] buffer = new byte[64 * 1024];
                try (InputStream input = getContext().getContentResolver().openInputStream(sourceUri);
                     FileOutputStream output = new FileOutputStream(partial)) {
                    if (input == null) throw new IllegalStateException("Could not read the selected backup file.");
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        output.write(buffer, 0, count);
                        copied += count;
                    }
                    output.getFD().sync();
                }
                if (copied < MIN_MODEL_BYTES) throw new IllegalStateException("The selected file is too small to be Sophie's model.");
                if (target.exists() && !target.delete()) throw new IllegalStateException("Could not replace the existing model file.");
                if (!partial.renameTo(target)) throw new IllegalStateException("Could not save the restored model.");
                JSObject response = new JSObject();
                response.put("restored", true);
                response.put("sizeBytes", copied);
                response.put("modelName", MODEL_FILE);
                call.resolve(response);
            } catch (Exception error) {
                if (partial.exists()) partial.delete();
                call.reject("Could not restore Sophie's offline brain: " + error.getMessage(), error);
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
