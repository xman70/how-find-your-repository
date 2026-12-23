# R8 rules for apps that use :core:tracking.
#
# MediaPipe Tasks 1.3.0 ships no consumer rules (checked in CI by
# scripts/probe_dependency_facts.py; ARCHITECTURE §18). Its Java classes are called from its
# native library and its protocol-buffer messages are read by reflection, so R8 cannot see
# every use. They are kept whole.
-keep class com.google.mediapipe.** { *; }

# Two libraries that MediaPipe uses need rules too, and ship none. Until Phase 8 only the first of
# the next three rules was here, and the face model could not start in the release build, although
# it did in every debug build: "Face detection could not start". Building the release did not show
# it; running it did (CI run 51413585631, TEST_PLAN TP-REL-03). ADR-049 has the evidence.
#
# Flogger, MediaPipe's logging library, finds its backend by class name. It finds the class that a
# logger belongs to by looking for FluentLogger on the call stack. R8 had moved forEnclosingClass()
# into its callers, so MediaPipe's Graph class failed to load: "no caller found on the stack for".
-keep class com.google.common.flogger.backend.system.** { *; }
-keep class com.google.common.flogger.FluentLogger {
    public static com.google.common.flogger.FluentLogger forEnclosingClass();
}

# Protocol buffers read the fields of their messages by name. MediaPipe's own messages are kept
# above, but it also uses messages of the library itself, such as Any for the options of a task:
# "Field typeUrl_ for ... not found".
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }

# Two MediaPipe framework methods name protocol-buffer classes that no MediaPipe 1.3.0 artifact
# contains: GraphProfiler.getCalculatorProfiles() and Graph.loadBinaryGraphTemplate(...). R8
# reported both as missing in CI run 48276495565, and these are the rules it generated. The
# classes are absent from debug builds too, so the rules change nothing at run time. The task
# runner that Face Landmarker uses calls Graph.loadBinaryGraph(CalculatorGraphConfig) and
# neither of these methods (its bytecode, printed by the same run's dependency-facts job).
-dontwarn com.google.mediapipe.proto.CalculatorProfileProto$CalculatorProfile
-dontwarn com.google.mediapipe.proto.GraphTemplateProto$CalculatorGraphTemplate

# ADR-020: these libraries are excluded from the build. MediaPipe refers to them only in code
# that EyeAccess never runs: the usage logger, replaced by its no-op logger at build time, and
# the LiteRT-LM image embedder.
-dontwarn com.google.android.datatransport.**
-dontwarn com.google.ai.edge.litertlm.**
