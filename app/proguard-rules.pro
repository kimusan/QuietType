# JNI surfaces: native code calls back into these Java classes by name, so
# R8 must not rename or remove them.

# libsherpa-onnx-jni.so looks up com.k2fsa.sherpa.onnx.* classes and their
# fields/methods when the recognizer APIs are used.
-keep class com.k2fsa.sherpa.onnx.** { *; }

# libquiettype-llama.so calls dk.schulz.quiettype.llama.* methods by name
# (llama-android module bridge).
-keep class dk.schulz.quiettype.llama.** { *; }
