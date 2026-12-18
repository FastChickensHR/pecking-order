# Security Policy

## Reporting a vulnerability

Please report vulnerabilities through **GitHub's private vulnerability reporting** for this repository: [Report a vulnerability](https://github.com/FastChickensHR/pecking-order/security/advisories/new).

**Do not open a public issue for a security vulnerability.** Public issues are visible to everyone at once. Private reporting lets us fix the problem before it is disclosed.

If private reporting fails you for any reason, the human backstop is **contact@fastchickenshr.com**.

## What to look for

The command reads processes written in Peck or JSON and writes SVG pictures, laid-out files and Markdown entries into the folders it is given. Of most interest: a process that makes it write outside those folders, or one whose words come out unescaped in the SVG it draws.

## Supported versions

Only the **latest commit on `main`** is supported until the first tagged release. After that, only the latest tagged release is supported.
