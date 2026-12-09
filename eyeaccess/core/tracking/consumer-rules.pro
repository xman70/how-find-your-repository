# R8 rules for apps that use :core:tracking.
#
# MediaPipe Tasks 1.3.0 ships no consumer rules (checked in CI by
# scripts/probe_dependency_facts.py; ARCHITECTURE §18). Its Java classes are called from its
# native library and its protocol-buffer messages are read by reflection, so R8 cannot see
# every use. They are kept whole.
-keep class com.google.mediapipe.** { *; }

# Flogger, which MediaPipe logs through, finds its backend by class name.
-keep class com.google.common.flogger.backend.system.** { *; }

# ADR-020: these libraries are excluded from the build. MediaPipe refers to them only in code
# that EyeAccess never runs: the usage logger, replaced by its no-op logger at build time, and
# the LiteRT-LM image embedder.
-dontwarn com.google.android.datatransport.**
-dontwarn com.google.ai.edge.litertlm.**
