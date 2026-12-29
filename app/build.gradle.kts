plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
dependencies { implementation("com.google.ai.edge.litertlm:litertlm-android:latest.release"); testImplementation("junit:junit:4.13.2") }
android {
 namespace="com.replyassistant";compileSdk=35
 defaultConfig { applicationId="com.replyassistant";minSdk=26;targetSdk=35;versionCode=3;versionName="1.2" }
 compileOptions { sourceCompatibility=JavaVersion.VERSION_17;targetCompatibility=JavaVersion.VERSION_17 }
}
kotlin {
 compilerOptions {
  jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
 }
}
