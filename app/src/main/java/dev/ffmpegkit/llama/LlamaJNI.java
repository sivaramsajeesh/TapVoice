package dev.ffmpegkit.llama;

/** JNI entry points for llama-android 0.1.1, CPU only. See res/raw/llama_notices.txt. */
public final class LlamaJNI {
  static {
    for (String lib :
        new String[] {"c++_shared", "ggml-base", "ggml-cpu", "ggml", "llama", "llama_jni"})
      System.loadLibrary(lib);
  }

  public native long nativeLoadModel(String path, int context, int threads, int gpu);

  public native String nativeComplete(
      long handle,
      String user,
      String system,
      int tokens,
      float temperature,
      float topP,
      int topK,
      int seed);

  public native void nativeReleaseModel(long handle);
}
