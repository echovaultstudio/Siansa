# AI features

All AI in Siansa is **optional**. The "smart" features (mixes, radios, search by sound) come from Siansa Beats (or
AudioMuse-AI) on your own server, which isn't a chatbot: it analyses how your music sounds. The only outside AI is the AI service you
pick for mix titles and sound searches, and only if you set one up.

## Mix titles and sound searches

**With Siansa Beats:** set the AI up once, on Siansa Beats' page (Setup › **AI**, Siansa Beats 0.57 or newer). It then
names Siansa Beats' own mixes and also writes the title and sound search of the app's vibes, Today's mix when a vibe makes it, Create a Vibe's words
and the mood radios. The phone's AI is switched off by itself and isn't listed under Settings › Services; it comes
back if Siansa Beats is switched off or its AI is turned off. What's sent is the same as below, from Siansa Beats.

**Without Siansa Beats** (with AudioMuse-AI), or with a Siansa Beats that has no AI set up, the phone asks its own:
**Settings › Services › AI**: pick the service, then its key and a model. Picking a service fills in its usual
model; any model it offers works. **AI titles and sound searches** turns it on or off, and **Test** asks it to say
hello.

| Service | What it needs |
|---|---|
| **OpenRouter** (the default) | An API key from [openrouter.ai](https://openrouter.ai): many models from one account. Usual model `google/gemini-2.5-flash`. |
| **OpenAI** | An API key from platform.openai.com. Usual model `gpt-4.1-mini`. |
| **Anthropic** | An API key from console.anthropic.com. Usual model `claude-haiku-4-5`. |
| **Google Gemini** | An API key from Google AI Studio. Usual model `gemini-2.5-flash`. |
| **Mistral** | An API key from console.mistral.ai. Usual model `mistral-small-latest`. |
| **Groq** | An API key from console.groq.com. Usual model `llama-3.3-70b-versatile`. |
| **Ollama** | Ollama on your own network: its address (like `192.168.1.10:11434`) and a model you've pulled. No key, and nothing leaves your network. |
| **Other** | Any other service with an OpenAI-style API (Hetzner, LM Studio, LocalAI, vLLM…): its address, a key if it asks for one, and a model's id. For Hetzner: `https://inference.hetzner.com/v1`, an inference token from its console (it starts with `hit_`), and `zai-org/GLM-5.3-Flash` (the console's "GLM 5.3 Flash"), which suits titles best. |

A small model is plenty: the answers are a title and a line or two. Some models think before they answer (GLM, Qwen):
Other is asked not to, both ways there are, and any thinking in an answer is left out. If a model only ever thinks, Siansa says
so: choose one without thinking.

With it on, for each vibe or Create a Vibe description the AI writes:

- a **title** for the mix,
- a **sound search** for your sound service (what the music should sound like),
- up to three of its **sound concepts** to steer the search towards or away from.

**What's sent:** the vibe's guidance or your words in Create a Vibe, the day and time, the kind of audio device (for example
"car Bluetooth"), what Use the moment allows (see below), and the titles and artists of your last 20 plays.
Your library is never sent.

**Without AI** (or when it's unavailable, or an answer uses one of the vibe's "never use these words"), the
vibe's fallback sound search is used, or your words in Create a Vibe as they are. You still get a mix; only the title is
plainer.

## Situation

**Settings › Mixes › Use the moment** lets your mixes suit what's going on around you. It's one page for whoever makes
Home's mixes: the mixes made on this phone (Today's mix, a vibe's) take all of it (without a sound service the weather, the
movement and the light, as genres that suit them); while Siansa Beats makes Home's mixes,
its mixes of now, and from 1.8 its Today's mix, take the weather, the movement and the light too, and each switch says what Siansa Beats does with it.
Change one of those three and Siansa Beats' mixes are asked for again as you leave the page; a pull down on Home asks
at any time. Each part is switched on by itself,
and is read once when a mix is made, never in the background. Weather needs Android's permission for your approximate
location, Movement the one for physical activity: the page says so when one is switched on without it, with **Allow** to
give it:

| Part | How it's read |
|---|---|
| **Weather** | Rain, sun, cold, sunset. From Open-Meteo, with your approximate location rounded to about 10 km, only to ask it. The location isn't kept. Off until you switch it on. With it on, Siansa Beats gets one word for the weather (rain, snow, clear…), never the location: it names its mixes of now ("Rainy Folk") and, from 1.7, a clear sky brings their brighter songs and leaves the darkest out. |
| **Movement** | Sitting, walking or running, from the phone's step counter. Off until you switch it on. With it on, Siansa Beats (1.7) gets one word (still, walking or running) with the app's ask for its mixes: on a run its mixes of now lead with the livelier kinds of what you play at this hour and leave each kind's slowest songs out, and one can be named for it ("Running Indie Rock"). |
| **Light** | A dark room or daylight, from the light sensor. Off until you switch it on. With it on, Siansa Beats (1.7) gets one word (dark, dim or bright): in a dark room the calmer mixes of now come first, with their calmer songs. |
| **Charging** | Whether the phone is charging, or its battery is low. Off until you switch it on. |
| **Listening device** | Phone speaker, headphones or Bluetooth (a car suggests driving). On by default. |

With AI, the situation goes into the AI's prompt as one line ("light rain, 9 °C, evening; walking; in a dark
room"). Without AI, it nudges the search by sound directly: rain and dark rooms lean calm and acoustic, sun and
heat upbeat, running energetic.
