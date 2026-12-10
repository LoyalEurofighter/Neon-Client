# Third-party notices

## Anubis (GPL-3.0-only)

The files in `src/client/java/com/neonclient/module/impl/render/nameprotect/`
(`NameMatcher.java`, `AliasPolicy.java`, `ProtectedText.java`) and
`module/impl/misc/{FakeStatsModule,SlowSwingModule,CoordSnapperModule,AutoReconnectModule,LegitAutoToolModule}.java`
(from the Anubis modules of the same names) are derived from the NameProtect module of
**Anubis** by **4ldenz** (https://github.com/4ldenz/Anubis-client), licensed under the
**GNU General Public License v3.0 (GPL-3.0-only)**. They were ported to Neon Client's Yarn mappings and
modified (own settings glue, no hover rewriting, no Bedrock-prefix handling, different staff-word list).

Those files stay under GPL-3.0-only. **Neon-Client itself is MIT-licensed.** Distributing a build that contains
these files means the combined work has to be offered under GPL-3.0 (with the source), so the repository owner
must either relicense the project to GPL-3.0 or remove these files before releasing builds. See the pull request
description for details.
