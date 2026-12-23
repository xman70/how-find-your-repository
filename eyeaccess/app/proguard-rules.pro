# Project-specific R8 rules for EyeAccess.
#
# None are needed here. The AndroidX and Kotlin libraries ship their own consumer rules, and the
# rules for MediaPipe, which ships none, are in core/tracking/consumer-rules.pro (ADR-020). The
# release build itself is run on emulators in every CI run (TEST_PLAN TP-REL-03), because R8 can
# break code that a debug build never shows.
