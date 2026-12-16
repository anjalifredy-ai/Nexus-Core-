# Keep JNI entry points stable when native runtime components are integrated.
-keepclasseswithmembernames class * { native <methods>; }
