# Assistant design
- Platform: Android (vivo V2404, Android 16), Kotlin, minimum SDK 26
- Every tool returns Ok | Ambiguous | NotFound
- Action tools accept only resolved IDs, never raw names
- Ambiguity is enforced by code, not by the model
- ask_user is a real tool; tasks survive across turns
- No LLM until Milestone 3

## Speech decisions
- STT: Android on-device recognizer, en-IN, offline pack installed (best for my accent and Tamil names). Vosk and Whisper tried and rejected.
- Contact names and aliases are passed as biasing strings (API 33+).
- Never auto-pick on a close-but-uncertain match: ask "Did you say X?"
- TaskRunner stays the single brain; voice is only input/output.

## UI
- All UI follows BRAND.md. Colours come only from the theme (ui/theme). No hard-coded colours or Color(0x...) outside Color.kt.