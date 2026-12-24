# Project-specific R8 rules for EyeAccess.
#
# The AndroidX and Kotlin libraries ship their own consumer rules, and the rules for MediaPipe,
# which ships none, are in core/tracking/consumer-rules.pro (ADR-020). The release build itself is
# run on emulators in every CI run (TEST_PLAN TP-REL-03), because R8 can break code that a debug
# build never shows.

# Navigation 3 writes the class name of every open screen into Android's saved state and later looks
# the class up by that name (NavKeySerializer). R8 may choose other names in every version. With the
# names kept, a version can also read a state that an earlier version saved (ADR-049).
-keepnames class * implements androidx.navigation3.runtime.NavKey
