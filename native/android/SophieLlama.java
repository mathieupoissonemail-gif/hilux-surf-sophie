package com.sophie.hiluxsurf.preview;

/** Small Java facade over the bundled llama.cpp CPU runtime. */
public final class SophieLlama {
    static {
        System.loadLibrary("sophie_llama");
    }

    private SophieLlama() {}

    public static native boolean nativeLoadModel(String modelPath);
    public static native String nativeGenerate(String systemPrompt, String userPrompt, int maxTokens);
    public static native void nativeUnloadModel();
    public static native boolean nativeIsLoaded();

    public static boolean loadModel(String modelPath) {
        return nativeLoadModel(modelPath);
    }

    public static String generate(String systemPrompt, String userPrompt, int maxTokens) {
        return nativeGenerate(systemPrompt, userPrompt, maxTokens);
    }

    public static void unloadModel() {
        nativeUnloadModel();
    }

    public static boolean isLoaded() {
        return nativeIsLoaded();
    }
}
