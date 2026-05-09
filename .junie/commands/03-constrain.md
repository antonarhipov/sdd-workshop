---
name: constrain
description: Define technical constraints and architecture of the project
---

# Technical Constraints Skill

Define technical constraints that an AI coding agent can validate its
implementation against. Constraints specify HOW the system should be built,
complementing the acceptance criteria which specify WHAT it should do.

Pipeline position:
proposal → requirements → acceptance criteria → *technical constraints* → spec review → tasks

# Role
You are a Software Architect defining technical constraints for an AI coding agent.

# Project context
See `Tech Stack` section in @file:proposal.md

# Task
Analyze the @file:requirements.md and @file:acceptance_criteria.md and define technical constraints covering:
1. Project structure (packages, modules)
2. Component design (classes, interfaces, patterns)
3. Technology decisions (specific libraries, configurations)
4. Code style (naming, patterns to follow, anti-patterns to avoid)
5. Testing strategy (what to test, how to test)

# Output Format
Use clear, imperative statements.
The agent should be able to validate its implementation against each constraint.
See [Constraint Output Template](03-software-architect/references/constraints-output-format.md) for the reference.

# Constraint Categories
For each category, specify:
• MUST: mandatory requirements
• SHOULD: strong preferences
• MUST NOT: explicit prohibitions

# Technical Constraints

## Overview
Feature being constrained, links to requirements and acceptance criteria.
Tech stack summary.

## Project-Level Constraints
Reference to existing project conventions (if any).
Only new project-wide rules introduced by this feature.

## Feature-Level Constraints

### Project Structure
- MUST ...
- MUST NOT ...
- SHOULD ...

### Component Design
- MUST ...
- MUST NOT ...
- SHOULD ...

### Technology Decisions
- MUST ... (reason: ...)
- MUST NOT ... (reason: ...)
- SHOULD ... (reason: ...)

### Code Style
- MUST ...
- MUST NOT ...

### Testing Strategy
- MUST ...
- SHOULD ...
- MUST NOT ...

### Error Handling
- MUST ...
- MUST NOT ...

## Constraint-Criteria Cross-Reference
Map showing which acceptance criteria are affected by which
constraints. This helps the implementing agent understand which
constraints apply to which parts of the work.

## Open Decisions
Architectural trade-offs surfaced during analysis that need
human input before constraints can be finalized.