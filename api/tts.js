// Vercel serverless function: generates Sophie's HD voice on the server using GEMINI_API_KEY.
const TTS_MODEL = process.env.GEMINI_TTS_MODEL || 'gemini-3.8-flash-lite-tts';

export default async function handler(req, res) {
  res.setHeader('Cache-Control', 'no-store');

  if (req.method === 'GET') {
    return res.status(200).json({
      configured: Boolean(process.env.GEMINI_API_KEY),
      model: TTS_MODEL
    });
  }

  if (req.method !== 'POST') {
    res.setHeader('Allow', 'GET, POST');
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const key = process.env.GEMINI_API_KEY;
  if (!key) {
    return res.status(503).json({
      error: 'Gemini is not configured yet. Add GEMINI_API_KEY in Vercel Project Settings -> Environment Variables, then redeploy.'
    });
  }

  const body = req.body || {};
  const text = String(body.text || '').trim();
  const voice = String(body.voice || 'Sulafat').trim();

  if (!text) {
    return res.status(400).json({ error: 'Missing text to speak.' });
  }

  try {
    const upstream = await fetch(
      'https://generativelanguage.googleapis.com/v1beta/models/' + encodeURIComponent(TTS_MODEL) + ':generateContent?key=' + encodeURIComponent(key),
      {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          contents: [{ parts: [{ text: text.slice(0, 700) }] }],
          generationConfig: {
            responseModalities: ['AUDIO'],
            speechConfig: {
              voiceConfig: {
                prebuiltVoiceConfig: { voiceName: voice }
              }
            }
          }
        })
      }
    );

    const data = await upstream.json();
    if (!upstream.ok) {
      const message = (data && data.error && data.error.message) || 'Google Gemini TTS request failed';
      return res.status(upstream.status).json({ error: message });
    }

    const part = data && data.candidates && data.candidates[0] && data.candidates[0].content &&
                 data.candidates[0].content.parts && data.candidates[0].content.parts[0];
    if (!part || !part.inlineData || !part.inlineData.data) {
      return res.status(502).json({ error: 'No audio returned by Gemini TTS.' });
    }

    return res.status(200).json({
      audioBase64: part.inlineData.data,
      mimeType: part.inlineData.mimeType || 'audio/L16;codec=pcm;rate=24000'
    });
  } catch (err) {
    return res.status(502).json({
      error: 'Could not contact Google Gemini TTS.'
    });
  }
}
