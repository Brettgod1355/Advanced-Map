/*
 * SPDX-License-Identifier: BSD-2-Clause
 * Copyright (c) 2026, Brettgod1355 <github.com/Brettgod1355>
 * See LICENSE for redistribution conditions and disclaimer.
 */
package com.advancedmap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Fails the build if the plugin's own sources use anything the Plugin Hub rejects.
 * <p>
 * The patterns come from the Hub wiki, the packager's disallowed-API file, the Hub's own agent
 * rulebook and what its reviewers have written on pull requests. Comments and string literals are
 * stripped before matching, so a word in a sentence does not count; only code does. This test
 * itself uses {@code java.nio} to read the sources, which is fine: the rules bind {@code src/main},
 * and nothing under {@code src/test} ships.
 */
public class HubRulesTest
{
	private static final Path MAIN_SOURCES = Paths.get("src", "main", "java");
	private static final Path MAIN_RESOURCES = Paths.get("src", "main", "resources");

	/** Pattern, then the rule and where it comes from. */
	static final String[][] FORBIDDEN = {
		{"java\\.lang\\.reflect", "reflection is forbidden (Hub wiki, Rejected features)"},
		{"Class\\.forName\\(", "reflection is forbidden (Hub wiki)"},
		{"\\.getDeclared(Method|Field|Constructor)s?\\(", "reflection is forbidden (Hub wiki)"},
		{"\\.getMethod\\(", "reflection is forbidden (Hub wiki)"},
		{"\\bStackWalker\\b", "reading the call stack is introspection a reviewer asks about (shared rules)"},
		{"\\.getStackTrace\\(|Thread\\.dumpStack\\(", "reading or dumping the stack is not for a plugin (shared rules)"},
		{"\\.printStackTrace\\(", "printStackTrace writes to System.err; use a logger (review bot, plugin-hub#17265)"},
		{"\\b(VarHandle|MethodHandles?)\\b", "handles are reflection (reviewer, plugin-hub#17424)"},
		{"java\\.lang\\.management", "management beans are not allowed (reviewer, plugin-hub#17424)"},
		{"Thread\\.sleep\\(", "Thread.sleep is not allowed; use a scheduled executor (reviewer, plugin-hub#16712)"},
		{"\\.interrupt\\(\\)", "Thread.interrupt is not allowed (reviewer, plugin-hub#16712)"},
		{"awaitTermination\\(", "never block in shutDown; use shutdownNow (Hub AGENTS.md)"},
		{"java\\.awt\\.Desktop", "use LinkBrowser, not Desktop (reviewer, plugin-hub#16712)"},
		{"LinkBrowser\\.open\\(", "LinkBrowser.open is not allowed; only LinkBrowser.browse (Hub wiki, 2026-10-05)"},
		// the system clipboard is no hook (the report's picture; owner 2026-11-06); any other use of the Toolkit still fails
		{"\\bToolkit\\b(?!\\.getDefaultToolkit\\(\\)\\.getSystemClipboard\\(\\))",
			"no JVM-wide hooks through the Toolkit (shared rules); only its system clipboard"},
		{"java\\.awt\\.Robot|\\.dispatchEvent\\(", "no injected input (Jagex rules, Hub wiki)"},
		// ClientUI only as the one injected field and its one call, requestFocus(), which a reviewer accepted for
		// giving the game the keyboard back (plugin-hub#17431; owner 2026-11-17): any other mention of the type or use
		// of the field fails, on one line or wrapped
		{"\\bClientUI\\b(?! clientUI;)|forceFocus\\(|setExtendedState\\(|toFront\\(|setAlwaysOnTop\\(",
			"no manipulation of the client window (Hub wiki)"},
		{"\\bclientUI\\b(?!;|\\.requestFocus\\(\\);)", "ClientUI only for requestFocus() (reviewer, plugin-hub#17431)"},
		{"KeyboardFocusManager", "KeyboardFocusManager is not allowed (reviewer, plugin-hub#17279)"},
		{"com\\.sun\\.jna", "JNA is not allowed (Hub wiki, 2026-10-05)"},
		{"\\bDesktop\\.getDesktop\\(", "Desktop is not allowed, also through a wildcard import; use LinkBrowser.browse (Hub wiki, 2026-10-05)"},
		{"\\.setCanSendPackets\\(", "a script that sends packets acts for the player and forces manual review (Hub wiki, 2026-10-05)"},
		{"addAWTEventListener", "JVM-wide input hooks are not allowed; use KeyManager (shared rules)"},
		{"System\\.(out|err)\\.", "system i/o, use a logger instead (review bot, plugin-hub#17265)"},
		{"System\\.getenv\\(", "environment access is not allowed (Hub review list)"},
		{"System\\.exit\\(", "a plugin never ends the client"},
		{"\\blog\\.info\\(", "INFO goes into every player's log: DEBUG for developer detail (Hub wiki, Plugin Development Logging)"},
		{"ChatMessageManager\\b.*\\.update\\(", "ChatMessageManager.update is a no-op (packager disallowed-apis)"},
		{"\\bSerializable\\b|\\bClassLoader\\b|defineClass\\(", "no Java serialization or class loading (Hub AGENTS.md)"},
		{"javax\\.sound", "javax.sound is not allowed; use the Notifier (Hub review list)"},
		{"Runtime\\.getRuntime\\(\\)", "no external processes (Hub wiki)"},
		{"ProcessBuilder", "no external processes (Hub wiki)"},
		{"\\.menuAction\\(", "client.menuAction is not allowed (reviewer, plugin-hub#15925)"},
		{"invokeMenuAction", "menu invocation is not allowed (Hub)"},
		{"hopToWorld\\(", "client.hopToWorld needs manual review and is not for this plugin (reviewer, plugin-hub#17120)"},
		{"\\.runScript\\(", "client scripts that act as input are automation (plugin-hub#12507); none are needed here"},
		{"java\\.io\\.(File|FileInputStream|FileOutputStream|FileReader|FileWriter|RandomAccessFile)\\b", "file i/o only through Filepath (reviewers, many PRs)"},
		{"java\\.nio\\.file", "file i/o only through Filepath (reviewers, many PRs)"},
		{"Filepath\\.Unchecked", "Filepath.Unchecked forfeits automated review for good (reviewer, plugin-hub#17456)"},
		{"JFileChooser", "use Filepath.Chooser (Hub AGENTS.md)"},
		{"RuneLite\\.(CACHE_DIR|RUNELITE_DIR)", "no files in RuneLite's directories directly (reviewer, plugin-hub#15978)"},
		{"HttpURLConnection", "use the injected OkHttpClient (Hub AGENTS.md)"},
		{"\\.openConnection\\(", "URL.openConnection is not allowed (review bot, plugin-hub#17265)"},
		{"java\\.net\\.http", "use the injected OkHttpClient (Hub AGENTS.md)"},
		{"new OkHttpClient", "never construct an OkHttpClient; inject it (packager disallowed-apis)"},
		{"new Gson(Builder)?\\(", "never construct a Gson; inject it (packager disallowed-apis)"},
		{"\\bWidgetInfo\\b", "use InterfaceID, not WidgetInfo (packager disallowed-apis)"},
		{"\\bWidgetID\\b", "use InterfaceID, not WidgetID (packager disallowed-apis)"},
		{"\\.getVar\\(", "use getVarbitValue, not getVar (packager disallowed-apis)"},
		{"\\.getResource\\(", "use getResourceAsStream, not getResource (reviewer, plugin-hub#15816)"},
		{"sun\\.misc\\.Unsafe", "no native memory access (Hub AGENTS.md)"},
		{"Object(Input|Output)Stream", "no Java serialization (Hub AGENTS.md)"},
		{"enabledByDefault\\s*=\\s*false", "do not disable the plugin by default (review bot, plugin-hub#17200)"},
		{"net\\.runelite\\.client\\.account", "account internals are disallowed (packager disallowed-apis)"},
		{"^\\s*package\\s+net\\.runelite", "the net.runelite namespace is not allowed (packager)"},
	};

	@Test
	public void mainSourcesUseNothingTheHubRejects() throws IOException
	{
		List<String> findings = new ArrayList<>();
		for (Path file : javaFiles(MAIN_SOURCES))
		{
			String source = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
			for (String violation : violations(source))
			{
				findings.add(file + ": " + violation);
			}
		}
		assertTrue("Plugin Hub rule violations:\n" + String.join("\n", findings), findings.isEmpty());
	}

	@Test
	public void testSourcesUseNoReflectionEither() throws IOException
	{
		// a reviewer reads the whole repository: reflection has been flagged in test code (plugin-hub#17424). The
		// client's cache is reached through GameCache, so a test stands in a cache of plain classes.
		List<String> findings = new ArrayList<>();
		for (Path file : javaFiles(Paths.get("src", "test", "java")))
		{
			String code = stripCommentsAndStrings(new String(Files.readAllBytes(file), StandardCharsets.UTF_8));
			if (Pattern.compile("java\\.lang\\.reflect|Class\\.forName\\(|\\.getDeclared(Method|Field|Constructor)s?\\(|\\.getMethods?\\("
				+ "|setAccessible\\(|newProxyInstance\\(").matcher(code).find())
			{
				findings.add(file.toString());
			}
		}
		assertTrue("reflection in test code: " + findings, findings.isEmpty());
	}

	@Test
	public void noServicesFileAndNoBuildArtifactsAreShipped() throws IOException
	{
		Path services = MAIN_RESOURCES.resolve("META-INF").resolve("services");
		assertFalse("META-INF/services must not exist (Hub AGENTS.md)", Files.exists(services));
		try (Stream<Path> all = Files.walk(Paths.get("src")))
		{
			List<String> artifacts = new ArrayList<>();
			all.filter(p -> p.toString().endsWith(".class") || p.toString().endsWith(".tmp"))
				.forEach(p -> artifacts.add(p.toString()));
			assertTrue("build artifacts under src: " + artifacts, artifacts.isEmpty());
		}
	}

	@Test
	public void theStandardBuildFindsEverythingItNeedsAndNothingItRejects() throws IOException
	{
		// The packager (plugin-hub-tooling, 2026-09-28 to 10-01) copies only src/main/java, src/main/resources and
		// lombok.config into a standard build, rejects class files and a runelite_plugin.json under resources,
		// and rejects a jar manifest that sets Class-Path.
		try (Stream<Path> dirs = Files.list(Paths.get("src", "main")))
		{
			List<String> extra = new ArrayList<>();
			dirs.map(p -> p.getFileName().toString())
				.filter(name -> !name.equals("java") && !name.equals("resources"))
				.forEach(extra::add);
			assertTrue("src/main holds directories the standard build never sees: " + extra, extra.isEmpty());
		}
		try (Stream<Path> all = Files.walk(MAIN_RESOURCES))
		{
			List<String> bad = new ArrayList<>();
			all.filter(p -> p.toString().endsWith(".class") || p.getFileName().toString().equals("runelite_plugin.json"))
				.forEach(p -> bad.add(p.toString()));
			assertTrue("resources the packager rejects: " + bad, bad.isEmpty());
		}
		String gradle = new String(Files.readAllBytes(Paths.get("build.gradle")), StandardCharsets.UTF_8);
		assertFalse("the jar manifest must not set Class-Path (packager)", gradle.contains("Class-Path"));
		String properties = new String(Files.readAllBytes(Paths.get("runelite-plugin.properties")), StandardCharsets.UTF_8);
		assertTrue("build=standard keeps the review bot (reviewers, many PRs)", properties.contains("build=standard"));
	}

	@Test
	public void iconIsARealPngWithinTheHubLimits() throws IOException
	{
		Path icon = Paths.get("icon.png");
		assertTrue("icon.png missing", Files.exists(icon));
		byte[] bytes = Files.readAllBytes(icon);
		assertTrue("icon.png is above the 256 KiB packager limit", bytes.length <= 256 * 1024);
		byte[] signature = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
		for (int i = 0; i < signature.length; i++)
		{
			assertEquals("icon.png is not a real PNG (byte " + i + ")", signature[i], bytes[i]);
		}
		int width = readInt(bytes, 16);
		int height = readInt(bytes, 20);
		assertTrue("icon.png is " + width + "x" + height + "; the Hub allows at most 48x72", width <= 48 && height <= 72);
	}

	/**
	 * RuneLite's own LICENSE, which the Hub's reviewers hold a plugin's to (numbered conditions, a "Project
	 * maintainer:" line or other wrapping were rejected, plugin-hub#16712, #16590): only the holder's line may differ.
	 */
	private static final String[] LICENSE_TEMPLATE = {
		"BSD 2-Clause License",
		"",
		"Copyright (c) 2016-2017, Adam <Adam@sigterm.info>",
		"All rights reserved.",
		"",
		"Redistribution and use in source and binary forms, with or without",
		"modification, are permitted provided that the following conditions are met:",
		"",
		"* Redistributions of source code must retain the above copyright notice, this",
		"  list of conditions and the following disclaimer.",
		"",
		"* Redistributions in binary form must reproduce the above copyright notice,",
		"  this list of conditions and the following disclaimer in the documentation",
		"  and/or other materials provided with the distribution.",
		"",
		"THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS \"AS IS\"",
		"AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE",
		"IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE",
		"DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE",
		"FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL",
		"DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR",
		"SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER",
		"CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,",
		"OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE",
		"OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.",
	};

	@Test
	public void licenseIsTheHubTemplateWithOnlyTheHolderChanged() throws IOException
	{
		String[] license = new String(Files.readAllBytes(Paths.get("LICENSE")), StandardCharsets.UTF_8)
			.replace("\r\n", "\n").split("\n", -1);
		assertEquals("LICENSE must have the template's lines, and a line break at the end", LICENSE_TEMPLATE.length + 1,
			license.length);
		assertEquals("", license[LICENSE_TEMPLATE.length]);
		for (int i = 0; i < LICENSE_TEMPLATE.length; i++)
		{
			if (i == 2)
			{
				assertTrue("line 3 is the holder's: " + license[i], license[i].matches("Copyright \\(c\\) \\d{4}(-\\d{4})?, .+"));
				continue;
			}
			assertEquals("LICENSE line " + (i + 1) + " differs from RuneLite's", LICENSE_TEMPLATE[i], license[i]);
		}
	}

	@Test
	public void theGuardItselfCatchesEachRule()
	{
		// Prove the scanner fails on a violation, so a green run means something.
		assertEquals(1, violations("import java.lang.reflect.Method;\nclass X {}").size());
		assertEquals(1, violations("class X { void f() throws Exception { Thread.sleep(10); } }").size());
		assertEquals(1, violations("class X { Object g = new Gson(); }").size());
		assertEquals(1, violations("class X { void f() { log.info(\"x\"); } }").size());
		assertEquals(1, violations("class X { void f(Exception e) { e.printStackTrace(); } }").size());
		assertEquals(1, violations("class X { Object f = Filepath.Unchecked.getRooted(null); }").size());
		assertTrue(violations("class X { Object t = new TypeToken<java.util.List<String>>() {}; }").isEmpty());
		// the Toolkit only for its clipboard
		assertTrue(violations("class X { Object c = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard(); }")
			.isEmpty());
		// a listener breaks both rules: the Toolkit's and the input hook's
		assertEquals(2, violations("class X { void f() { Toolkit.getDefaultToolkit().addAWTEventListener(null, 0); } }")
			.size());
		assertEquals(1, violations("class X { Object s = Toolkit.getDefaultToolkit().getScreenSize(); }").size());
		// the Hub wiki's list as of 2026-12-09
		assertEquals(1, violations("import com.sun.jna.Native;\nclass X {}").size());
		assertEquals(1, violations("class X { Object d = Desktop.getDesktop(); }").size());
		assertEquals(1, violations("class X { void f() { b.setCanSendPackets(true); } }").size());
		// ...and ignores the same words in comments and strings.
		assertTrue(violations("// Thread.sleep( is forbidden\nclass X { String s = \"new Gson(\"; }").isEmpty());
		// two slashes inside a string are no comment: the code from there to the file's next string is still read
		// (a link's address hid most of MonsterInfo and the end of MapIcons from every rule)
		String sleeps = " void f() throws Exception { Thread.sleep(10); }\n String v = \"z\"; }";
		assertEquals(1, violations("class X { String u = \"https://x.y/\";\n" + sleeps).size());
		// nor does a quote as a character open a string
		assertEquals(1, violations("class X { char q = '\"';\n" + sleeps).size());
		// and a quote or two slashes inside a comment open nothing
		assertEquals(1, violations("/* \"it's\" */ // \"\nclass X {\n" + sleeps).size());
	}

	/** Every forbidden pattern found in code, with the rule it breaks. */
	static List<String> violations(String source)
	{
		String code = stripCommentsAndStrings(source);
		List<String> found = new ArrayList<>();
		for (String[] rule : FORBIDDEN)
		{
			if (Pattern.compile(rule[0], Pattern.MULTILINE).matcher(code).find())
			{
				found.add(rule[1] + " [" + rule[0] + "]");
			}
		}
		return found;
	}

	/** A string, a character, a line comment or a block comment: whichever starts first. */
	private static final Pattern LITERAL_OR_COMMENT = Pattern.compile(
		"\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'|//[^\\n]*|(?s:/\\*.*?\\*/)");

	private static String stripCommentsAndStrings(String source)
	{
		// in one pass, so two slashes inside a string are no comment and a quote inside a comment opens no string:
		// taken out one kind after another, a link's address lost its closing quote and the code after it was read
		// as a string up to the file's next quote
		return LITERAL_OR_COMMENT.matcher(source).replaceAll(found ->
			found.group().startsWith("\"") ? "\"\"" : found.group().startsWith("'") ? "''" : " ");
	}

	private static List<Path> javaFiles(Path root) throws IOException
	{
		List<Path> files = new ArrayList<>();
		if (!Files.exists(root))
		{
			return files;
		}
		try (Stream<Path> walk = Files.walk(root))
		{
			walk.filter(p -> p.toString().endsWith(".java")).forEach(files::add);
		}
		return files;
	}

	private static int readInt(byte[] bytes, int offset)
	{
		return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
			| ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
	}
}
