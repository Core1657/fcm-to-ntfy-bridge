require('dotenv').config();
const express = require('express');
const axios = require('axios');

const app = express();
app.use(express.json());

const NTFY_BASE_URL = process.env.NTFY_BASE_URL || 'https://ntfy.sh';
const NTFY_TOKEN = process.env.NTFY_TOKEN || '';
const PORT = Number(process.env.PORT || 3000);

function mapPriority(p) {
  if (p === 'high') return 4;
  if (p === 'urgent') return 5;
  return 3;
}

function mapToNtfyTopic(to) {
  const clean = String(to || '').replace(/^\/topics\//, '');
  return Buffer.from(clean)
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '') || 'default_fallback_topic';
}

app.post('/fcm/send', async (req, res) => {
  const payload = req.body || {};
  if (!payload.to) {
    return res.status(400).json({ error: 'Missing "to" field' });
  }

  const topic = mapToNtfyTopic(payload.to);
  const url = `${NTFY_BASE_URL}/${topic}`;

  const title = payload.notification?.title || 'New Message';
  const body = payload.notification?.body || '';
  const data = payload.data || {};

  const messagePayload = JSON.stringify({ title, body, data });

  const headers = {
    'Title': title,
    'Priority': mapPriority(payload.priority),
    'Tags': 'satellite',
    'Content-Type': 'text/plain'
  };

  if (NTFY_TOKEN) {
    headers['Authorization'] = `Bearer ${NTFY_TOKEN}`;
  }

  try {
    await axios.post(url, messagePayload, { headers, timeout: 5000 });

    return res.json({
      multicast_id: Math.floor(Math.random() * 1000000000),
      success: 1,
      failure: 0,
      canonical_ids: 0,
      results: [
        { message_id: `0:${Date.now()}%0000000000000000` }
      ]
    });
  } catch (err) {
    console.error('[ntfy forward failed]', err.message);
    return res.status(500).json({
      multicast_id: 0,
      success: 0,
      failure: 1,
      results: [{ error: 'Unavailable' }]
    });
  }
});

app.listen(PORT, () => {
  console.log(`FCM-to-ntfy bridge listening on http://localhost:${PORT}/fcm/send`);
  console.log(`Target ntfy: ${NTFY_BASE_URL}`);
});
