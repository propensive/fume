# Build the invocation-point `launcher` module as a plain (clean, no shell-preamble) assembly JAR.
# NOTE: `launcher` depends on fume-client as a PUBLISHED coordinate, resolved from ~/.ivy2/local
# (a `make run`/`make fume` publishes it there) and externalized against the GitHub release
# when it is released.
assembly:
	mill fume.launcher.assembly

# Releases are cut by tagging, not by make. Tag a commit CI has passed, with `git tag -s
# X.Y.Z && git push --tags`: the tag fires .github/workflows/release.yml, which runs the shared
# release.sh in propensive/.github. That gates on a signed tag, on CI already being green on that
# very commit, and on every pin being a release; publishes the library jars; repackages the
# executables against them; and generates the notes. If anything fails, the release and the tag
# are both deleted, so a retry is `git tag -d X.Y.Z && git tag -s X.Y.Z && git push --tags`. What
# this repository needs beyond the common path is declared in etc/release. This target survives
# only to say so.
release:
	@echo "Releases are triggered by tags, not by make. Once CI has passed on the commit:" >&2
	@echo "" >&2
	@echo "    git tag -s X.Y.Z && git push --tags" >&2
	@echo "" >&2
	@echo "See propensive/.github." >&2
	@exit 1

# Publish the library to the local ~/.ivy2 (config sanity check only — local bytes differ from
# Central, so burdock will NOT externalize a locally-published copy).
publishLocal:
	mill fume.__.publishLocal

# Repackage the launcher assembly into a self-fetching launcher with Burdock. The
# `burdock.externalize` macro wrapping `fume.fume` (in src/launcher/fume_launcher.scala) has
# already embedded `META-INF/burdock.deps` at compile time; running the repackager rewrites the JAR
# in place so published dependencies become on-demand `Burdock-Require` URLs and unpublished ones
# are inlined from `~/.cache/burdock`.
#
# Three publication homes are consulted: Maven Central (hashes resolved via deps.dev) for the
# third-party dependencies, and — via the `--github` hints — the release assets of the Soundness
# and proscala repositories, whose per-jar SHA-256 digests the repackager matches against the
# classpath. The Soundness jars synced into `~/.ivy2/local` are the release assets byte-for-byte,
# and the proscala release publishes the same jars its tarball carries, so both the components
# and the fork toolchain externalize; only fume-client (until it has a published home of its own)
# is inlined. Set GITHUB_TOKEN to lift the API rate limit; the requests are otherwise anonymous.
fume.jar: assembly
	cp out/fume/launcher/assembly.dest/out.jar fume.jar
	java -cp fume.jar soundness.repackage --github propensive/fume,propensive/pyrocosm,propensive/soundness,propensive/proscala

# Package the repackaged JAR as a native executable for this machine with the pinned `xek` builder
# (fetched into dist/xek and verified against etc/xek.tsv), requiring Java 25 as releases do.
fume: fume.jar xek-fetch
	dist/xek build --java-min 25 --java 25 fume.jar fume

# Fetch the pinned `xek` builder into dist/xek.
xek-fetch:
	./etc/shared xek-fetch.sh

install: fume
	cp fume ${HOME}/.local/bin/

# Run fume locally WITHOUT a Central release: publish the library to ~/.ivy2 so the launcher's
# published-coordinate dep resolves locally, assemble the launcher, and run it directly (no burdock
# repackage, so the local library jar is simply bundled — externalization needs the real Central
# jar and happens only in `make fume`).
#
# `clean fume.launcher` first: the launcher's dependency on fume-client is a fixed COORDINATE
# (e.g. 0.2.0), so Mill's cached resolution does not notice a fresh publishLocal under the same
# version, and the assembly silently bundles the previous jar.
run: publishLocal
	mill clean fume.launcher
	mill show fume.launcher.assembly
	java -jar out/fume/launcher/assembly.dest/out.jar

# Compile and run the test suite with the RELEASED fume pinned in etc/tools (`make tools`
# installs it), which discovers the suite from the assembly's META-INF/services/probably.Suite
# index. CI runs the same command. fume testing fume with a release of itself is the tool
# rule at work: what a repository runs is a release, never the build under test. `make
# test-plain` drives `Tests.invoke` in-process without fume.
# Temporary files and directories are galilei's `Scratch` loans, which delete what they made when
# their scope ends, however it ends: never the JDK's `createTempFile`/`createTempDirectory`, whose
# leftovers a long-lived JVM (a test run inside fume's daemon) keeps until it exits, and never
# `deleteOnExit`, which waits for that exit too.
check-scratch:
	! grep -rnE --include='*.scala' 'createTemp(File|Directory)|deleteOnExit' src

test:
	mill fume.test.assembly
	fume run -c out/fume/test/assembly.dest/out.jar $(TESTS)

test-plain:
	mill fume.test.assembly
	java -cp out/fume/test/assembly.dest/out.jar fume.runTests

# Check every source against Consequent Style and the project's own rules with flare (the
# release pinned in etc/tools; `make tools` installs it), as configured in
# .pyrocosm/flare/config.tel. Findings are warnings, and CI does not run this; PATHS restricts
# the check to files beneath them.
check: check-scratch
	flare check $(PATHS)

# Install the commands pinned in etc/tools (fume) through their releases' installers.
tools:
	./etc/shared tools.sh

# Install every library pinned in etc/refs, transitively, from GitHub Releases, as CI does.
sync-deps:
	./etc/shared sync-deps.sh

# Publish HEAD's libraries as a snapshot — a `snapshot-<hex>` pre-release named by the filtered
# tree of the commit, at version `<next version>-<hex>` — for a dependent repository to pin in
# its etc/refs before the next release. `LOCAL=1` stages and installs without publishing.
# The last line printed is the pin. See snapshot.sh in propensive/.github.
snapshot:
	./etc/shared snapshot.sh fume "$$(./mill show fume.client.publishVersion | tr -d '"')"

# Delete snapshot pre-releases older than DAYS (default 60) days.
snapshot-prune:
	./etc/shared snapshot-prune.sh fume $(DAYS)

dev:
	mill -w fume.client.compile

.PHONY: check check-scratch xek-fetch tools sync-deps snapshot snapshot-prune assembly release publishLocal run test test-plain dev install
