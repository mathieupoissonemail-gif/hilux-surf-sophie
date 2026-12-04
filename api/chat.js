// Vercel serverless function: keeps the Gemini API key on the server.
export default async function handler(req, res) {
  res.setHeader('Cache-Control', 'no-store');
  if (req.method === 'GET') {
    return res.status(200).json({ configured: Boolean(process.env.GEMINI_API_KEY) });
  }
  if (req.method !== 'POST') {
    res.setHeader('Allow', 'GET, POST');
    return res.status(405).json({ error: 'Method not allowed' });
  }
  const key = process.env.GEMINI_API_KEY;
  if (!key) return res.status(503).json({ error: 'Gemini is not configured yet. Add GEMINI_API_KEY in Vercel Project Settings → Environment Variables, then redeploy.' });
  try {
    const upstream = await fetch('https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=' + encodeURIComponent(key), {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(req.body)
    });
    const data = await upstream.json();
    if (!upstream.ok) {
      const message = data && data.error && data.error.message ? data.error.message : 'Google Gemini request failed';
      return res.status(upstream.status).json({ error: message });
    }
    return res.status(200).json(data);
  } catch (err) {
    return res.status(502).json({ error: 'Could not contact Google Gemini. Check Vercel server logs and internet access.' });
  }
}
