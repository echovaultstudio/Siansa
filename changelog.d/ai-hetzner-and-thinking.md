### Added
- **Hetzner** is one of the AI services for titles and sound searches (Settings › Connections › AI), with an API token
  from Hetzner's console and the name of one of its models.

### Fixed
- AI models that think before they answer (such as GLM or Qwen) gave no titles: all of the answer went on thinking.
  Hetzner and other services are now asked not to think, and thinking in an answer is left out.
