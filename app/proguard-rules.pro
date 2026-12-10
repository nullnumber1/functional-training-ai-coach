# WorkManager (pulled in by Glance) instantiates input mergers and workers reflectively.
# R8 full mode drops their constructors, so the widget session never runs in release builds.
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker {
    <init>(android.content.Context, androidx.work.WorkerParameters);
}
