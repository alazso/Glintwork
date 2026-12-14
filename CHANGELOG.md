# Changelog

All notable changes to Glintwork are documented here. This project follows
[Semantic Versioning](https://semver.org).

## [Unreleased]

### Added
- Enchantments are read from `plugins/Glintwork/enchantments`, one `<id>.yml` file each. A file with a mistake
  is not loaded, and the console names the file, the key and a fix for each mistake. The other files still load.
