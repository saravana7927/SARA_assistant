Read DESIGN.md and BRAND.md first. Do only this (UI theme, no logic changes):

1. Replace the default theme with the SARA palette from BRAND.md in
   ui/theme/Color.kt and Theme.kt: light and dark schemes, dynamicColor
   off, follows system theme. Add SaraColors (success, warning) exposed
   through the theme.
2. Set shapes (card 16dp, input 12dp, large 20-24dp) and spacing
   constants per BRAND.md section 7.
3. Update MainActivity and all composables to use only MaterialTheme
   roles. No hard-coded colours outside Color.kt. Mic button: primary
   when idle, secondary (teal) with a clear non-colour cue (icon change
   or label) while listening. Buttons 48-56dp high.
4. Add a unit test that fails if any Kotlin file outside Color.kt uses
   Color(0x..) or named Color constants, and a contrast test asserting
   at least 4.5:1 for each text/background pair in both themes. Report
   any pair that fails instead of silently changing the brand colours.
5. Use a simple placeholder for the logo; do not invent logo art.

Run gradlew testDebugUnitTest --rerun-tasks and gradlew assembleDebug.