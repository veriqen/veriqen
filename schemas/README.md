# Veriqen Schema Drafts

This directory contains machine-readable schema drafts for the Veriqen platform.

The first purpose of these files is not runtime validation in isolation.
It is to make the platform's maintainer-facing contracts explicit enough that:

- CLI output can stabilize,
- AI maintainers can reason about tool behavior,
- compatibility and migration artifacts can be versioned,
- and future implementation work has a concrete target.

Current focus:

- migration subsystem schemas.
- release transition artifact schemas.
- release index and release-validation schemas.
- workspace manifest schema.
- migration status schema.
- maintainer query schemas, including entity, validation, and unsafe-boundary lookup.
- eval schemas for confusion corpora, predictions, and reports.

These schemas are still draft material, but they should be treated as the seed of the
eventual compatibility and maintenance contract.
