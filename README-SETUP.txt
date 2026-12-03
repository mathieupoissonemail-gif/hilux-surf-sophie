HILUX SURF SOPHIE — SETUP & TEST GUIDE

This version connects BOTH Sophie's AI brain (/api/chat) and her HD voice (/api/tts) securely through Vercel so your Gemini API key never sits in the public webpage.

1. Create a Gemini API key in Google AI Studio: https://aistudio.google.com/app/apikey
2. In Vercel, open your project -> Settings -> Environment Variables.
3. Add a variable named GEMINI_API_KEY and paste your key as its value. Select Production (and Preview if desired), then Save.
4. Upload these updated files (keeping chat.js and tts.js inside the api/ folder) and Redeploy.
5. Open the app in Chrome on your phone, go to the HISTORY tab, and confirm "Secure server connection" says "Connected and ready".
