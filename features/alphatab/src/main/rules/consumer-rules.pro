# alphaSkia native classes are accessed via JNI/reflection and must not be stripped by R8
-keep class alphaTab.alphaSkia.** { *; }
-dontwarn alphaTab.alphaSkia.**

# Keep alphaTab core classes that are accessed reflectively
-keep class alphaTab.** { *; }
-dontwarn alphaTab.**
