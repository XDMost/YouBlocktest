# Сохраняем libGDX, gdx-gltf и классы плеера (нужно для рефлексии и JSON)
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn org.lwjgl.**
-dontwarn com.badlogic.gdx.jnigen.**
-dontwarn net.mgsx.gltf.**

-keep class com.badlogic.gdx.** { *; }
-keep interface com.badlogic.gdx.** { *; }
-keep class net.mgsx.gltf.** { *; }
-keep interface net.mgsx.gltf.** { *; }
-keep class com.most.youblock.game.** { *; }
-keep class com.most.youblock.player.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,Annotation
