### Fixed
- AI models that think before they answer (such as GLM or Qwen) gave no titles: all of the answer went on thinking.
  Services set up as **Other** (such as Hetzner's, at `https://inference.hetzner.com/v1`) are now asked not to think,
  and thinking in an answer is left out. A model name Hetzner doesn't know is said plainly.
