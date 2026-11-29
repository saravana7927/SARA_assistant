# Assistant design
- Platform: Android (vivo V2404, Android 16), Kotlin, minimum SDK 26
- Every tool returns Ok | Ambiguous | NotFound
- Action tools accept only resolved IDs, never raw names
- Ambiguity is enforced by code, not by the model
- ask_user is a real tool; tasks survive across turns
- No LLM until Milestone 3