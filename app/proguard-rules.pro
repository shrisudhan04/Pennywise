# Pennywise release build rules.
# Room, WorkManager, Compose and AndroidX ship their own keep rules; components named in the
# manifest (activity, SMS receiver) are kept by the build. Nothing here uses reflection.

# Keep line numbers so crash reports stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
