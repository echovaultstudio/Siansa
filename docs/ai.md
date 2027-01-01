# AI features

All AI in Siansa is **optional**. The smart parts, such as mixes and similar music, come from
[Siansa Beats](siansa-beats.md) on your own server. It analyses how your music sounds, and isn't a chatbot.

## What the AI does

If you set up an AI service, it:

- gives your mixes better names
- turns your words in [Create a Vibe](discovery.md#create-a-vibe) into a search for the right sound

Without it, you get the same kind of mixes with plainer names.

## Set it up

**With Siansa Beats**, set it up once on its own page, under Settings › **AI**. It then does this for the app too, and your
phone needs no AI of its own.

**Without Siansa Beats** (with AudioMuse-AI), go to **Settings › Services › AI**. Pick a service, enter its key and tap
**Test**. Siansa fills in a model that works.

| Service | What it needs |
|---|---|
| **OpenRouter** | A key from [openrouter.ai](https://openrouter.ai). One account for many models. |
| **OpenAI**, **Anthropic**, **Google Gemini**, **Mistral**, **Groq** | A key from their website |
| **Ollama** | The address of Ollama on your own network, such as `192.168.1.10:11434`, and a model you've pulled. Nothing leaves your home. |
| **Other** | Any service with an OpenAI-style API: its address, a key and a model's id |

A small model is plenty. Pick one that answers without thinking first.

## What's sent

- **From your phone**: what the mix is for or the words you typed, the day and time, what you allow below, the kind of
  headphones or speaker, and the titles and artists of your last 20 songs. Never your library.
- **From Siansa Beats**, for the names of its mixes: a mix's genres, energy and mood, three of its artists, and the moment.
  Never your listening. For Create a Vibe and vibes, it passes on what your phone would send.

## Situation

**Settings › Mixes › Use the moment** lets your mixes suit what's going on around you. Switch on only what you like:

| | What it does |
|---|---|
| **Weather** | Brighter songs on a sunny day, calmer ones in the rain. Android asks for your approximate location. It's rounded to about 10 km, sent only to Open-Meteo, and not kept. |
| **Movement** | Livelier songs when you walk or run. Android asks for permission. |
| **Light** | Calmer songs in a dark room. |
| **Charging** | Whether your phone is charging or low on battery. |
| **Listening device** | Speaker, headphones or car. |

They're read when a mix is made, never in the background. Siansa Beats gets only a word each for the weather, movement and
light, such as "rain" or "walking". The last two are for mixes your phone makes.
