# Consumer & library ProGuard/R8 rules for siphon-helper
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.rabeehip.siphon.helper.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }