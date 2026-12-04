# AI auto-categorization

AI auto-categorization lets a language model assign [tags](tags) to your installed apps. It is
opt-in and off by default. Nothing is sent anywhere until you configure an endpoint and test the
connection.

## What leaves your device

For each batch of apps the launcher sends:

- the app label and its package name,
- the store URL, only if you enable “Include store link”,
- the list of tags that already exist.

It does not send icons, screenshots, usage statistics, contacts or files. A test connection sends
no app data at all: it only lists models or sends a one-token `ping`.

The API key is stored in Keystore-encrypted preferences and is excluded from Android backup and the
in-app backup. It is never written to the launcher settings file.

A plain `http://` base URL sends the key and the app list over the network unencrypted. Use it only
on a network you trust; anything remote should be `https://`.

On Android 17, apps targeting the current SDK are blocked from local network addresses until local
network access is granted. The settings screen detects a private address (`10.x`, `172.16–31.x`,
`192.168.x`, `localhost`, `.local`) and offers to grant it. Without the grant, the connection fails
as a timeout rather than a permission error.

## Requirements

Any OpenAI-compatible Chat Completions endpoint works. Examples:

| Provider | Base URL | Notes |
|---|---|---|
| OpenAI | `https://api.openai.com/v1` | API key required |
| OpenRouter | `https://openrouter.ai/api/v1` | API key required |
| Ollama | `http://<host>:11434/v1` | local, no key |
| LM Studio | `http://<host>:1234/v1` | local, no key |

## Setup

1. Open Settings > Search > AI auto-categorization.
2. Enter the base URL and the model name. The base URL is the prefix before
   `/chat/completions`, so for most providers it ends with `/v1` — for example
   `https://api.openai.com/v1` or `http://localhost:11434/v1`. A pasted full
   `.../chat/completions` URL is accepted; trailing slashes do not matter.
3. Enter an API key if the endpoint needs one.
4. Tap **Test connection**. A successful test lists the available models; tap one to select it.
5. Enable AI auto-categorization.

The Enable switch stays disabled until the current URL, model, key and TLS setting have passed a
test. Changing any of them requires a new test.

## Running a categorization

Tap **Run AI categorization**. The dialog first shows how many apps will be processed, and how many
would lose their tags in replace mode. Press **Start**.

The progress dialog shows processed and tagged counts, the current app, and a “Waiting for model”
state while a request is in flight. Cancel stops the run; tags that were already written stay.

A run is not killed when you leave the settings screen. It only stops if the app process dies or
you cancel it.

## On-install tagging

With **Run on install** enabled, every newly installed app is tagged once. Updates of an existing
app are ignored. A single request is sent per install burst, after the configured delay, so the app
list has settled. Apps installed before you opted in are ignored.

This is the only automatic path. There is no periodic schedule and no retry: if a run fails, press
Run again. A hosted API costs roughly a few hundred tokens per install; a local model costs nothing
beyond the electricity.

## How existing tags are treated

There are two toggles, and the combination decides what happens:

| Configuration | Effect |
|---|---|
| Protect manual tags on, composite off (default) | Only apps without any tags are processed. |
| Composite on | AI tags are added beside existing tags. Nothing is removed. |
| Protect off, composite off | All tags on affected apps are replaced, including manual tags. |

Composite wins over replacement. The run dialog always states when replacement will happen, and a
reply without any valid tag never wipes an app's tags.

Existing tags win over invented ones: a tag the model proposes is matched case-insensitively to
your tag list and the existing spelling is used. Invented tags are dropped unless **Allow new tags**
is enabled; even then they are limited to 10 new tags per run. Generic tags such as “Other” or
“Misc” are rejected.

If no tags exist yet and new tags are disabled, no request is made. The dialog offers a one-tap way
to allow new tags instead.

## Slow backends

Local models can take minutes. The request timeout defaults to 180 seconds and can be raised to
300. Smaller batches (10 or 20 apps per request) keep one slow request from stalling a long run.

## Removing AI tags

**Remove all AI tags** deletes only rows created by this feature. Tags you created yourself are
untouched, and so is everything else.

## Insecure TLS

The TLS warning is literal: enabling it disables certificate and hostname checks for every request
this feature makes. Use it only for a backend you control, such as a local Ollama instance with a
self-signed certificate.
