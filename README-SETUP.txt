HILUX SURF SOPHIE — GEMINI CONNECTION

This version keeps your Gemini API key on Vercel's server, not in the public webpage or Firebase backup.

1. Create a Gemini API key in Google AI Studio: https://aistudio.google.com/app/apikey
2. In Vercel, open the hilux-surf-sophie-test project → Settings → Environment Variables.
3. Add a variable named GEMINI_API_KEY and paste the key as its value. Select Production (and Preview if desired), then Save.
4. Redeploy the project. The History tab should show “Connected and ready”.

Do not paste the key into chat or into the app.

Notes: Existing saved conversations and memories remain browser-local in IndexedDB. This enables Gemini chat with the recent local memory context, but does not yet make memories sync across phones. Gemini HD voice still uses the phone fallback until a secure server-side TTS route is added.
