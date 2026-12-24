package com.iudi.robloxai;

final class OfflineModelEngine {
    static {
        System.loadLibrary("iudi_llama");
    }

    private OfflineModelEngine() {}

    static native boolean loadModel(String path);

    static native String generate(String prompt, int maxTokens);
}
