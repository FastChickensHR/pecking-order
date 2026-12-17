# Security Policy

## Reporting a vulnerability

Please report vulnerabilities through **GitHub's private vulnerability reporting** for this repository: [Report a vulnerability](https://github.com/FastChickensHR/pecking-order/security/advisories/new).

**Do not open a public issue for a security vulnerability.** Public issues are visible to everyone at once. Private reporting lets us fix the problem before it is disclosed.

If private reporting fails you for any reason, the human backstop is **contact@fastchickenshr.com**.

## What to look for

The command reads JSON definitions and writes SVG, BPMN and Markdown files into the folder it is given. Of most interest: a definition that makes it write outside that folder, or one whose words come out unescaped in the SVG or BPMN it writes.

## Supported versions

Only the **latest commit on `main`** is supported until the first tagged release. After that, only the latest tagged release is supported.
