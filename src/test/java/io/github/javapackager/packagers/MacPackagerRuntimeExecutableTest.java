package io.github.javapackager.packagers;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.javapackager.model.MacConfig;
import io.github.javapackager.utils.VelocityUtils;
import io.github.javapackager.utils.XMLUtils;

/**
 * Checks that the JRE bundle gets the main executable its Info.plist names.
 */
public class MacPackagerRuntimeExecutableTest {

	@TempDir
	File tempDir;

	@Test
	public void findsTheJliLibraryInAJreBundle() throws Exception {
		// a vendor JDK bundle: the runtime's home is Contents/Home, with the library directly in lib
		File home = new File(tempDir, "jdk.jdk/Contents/Home");
		Path jli = writeFile(new File(home, "lib/libjli.dylib"));

		assertEquals(jli.toFile(), MacPackager.findJliLibrary(home));
	}

	@Test
	public void findsTheJliLibraryBelowLib() throws Exception {
		// a flat runtime, JDK 8 style: the library sits in lib/jli, so the search must recurse
		File home = new File(tempDir, "jre");
		writeFile(new File(home, "lib/libjvm.dylib"));
		Path jli = writeFile(new File(home, "lib/jli/libjli.dylib"));

		assertEquals(jli.toFile(), MacPackager.findJliLibrary(home));
	}

	@Test
	public void findsNoJliLibraryWithoutOne() throws Exception {
		// a runtime without the library, e.g. one built for another platform
		File home = new File(tempDir, "jre");
		writeFile(new File(home, "lib/libjvm.dylib"));

		assertNull(MacPackager.findJliLibrary(home));
	}

	@Test
	public void copiesTheJliLibraryAsARealFile() throws Exception {
		MacPackager packager = macPackager();
		// vendor runtimes link the library, the copy must not be a link itself
		Path target = writeFile(new File(packager.getJreDestinationFolder(), "lib/jli/libjli.dylib"));
		Path link = new File(packager.getJreDestinationFolder(), "lib/libjli.dylib").toPath();
		Files.createSymbolicLink(link, target);

		packager.copyRuntimeExecutable();

		Path copy = new File(packager.getAppFile(), "Contents/PlugIns/jre.jre/Contents/MacOS/libjli.dylib").toPath();
		assertTrue(Files.exists(copy), copy + " doesn't exist");
		assertFalse(Files.isSymbolicLink(copy), copy + " is a symbolic link");
		assertTrue(Files.isRegularFile(copy), copy + " isn't a regular file");
		assertArrayEquals(Files.readAllBytes(target), Files.readAllBytes(copy));
		assertEquals("libjli.dylib", packager.getRuntimeExecutableName());
	}

	@Test
	public void namesTheRuntimeExecutableInThePlist() throws Exception {
		MacPackager packager = macPackager();
		writeFile(new File(packager.getJreDestinationFolder(), "lib/libjli.dylib"));
		packager.copyRuntimeExecutable();

		String plist = renderRuntimeInfoPlist(packager);

		assertTrue(plist.contains("<key>CFBundleExecutable</key>"), plist);
		assertTrue(plist.contains("<string>libjli.dylib</string>"), plist);
	}

	@Test
	public void namesNoRuntimeExecutableWithoutOne() throws Exception {
		MacPackager packager = macPackager();
		writeFile(new File(packager.getJreDestinationFolder(), "lib/libjvm.dylib"));
		packager.copyRuntimeExecutable();

		String plist = renderRuntimeInfoPlist(packager);

		// no dead CFBundleExecutable: it would name an executable the bundle doesn't have
		assertFalse(plist.contains("CFBundleExecutable"), plist);
		assertNull(packager.getRuntimeExecutableName());
	}

	/**
	 * A MacPackager with the app structure of the hello-world sample, enough for the JRE bundle folders.
	 */
	private MacPackager macPackager() throws Exception {
		MacPackager packager = new MacPackager();
		MacConfig macConfig = new MacConfig();
		macConfig.setAppId("io.github.javapackager.samples.HelloWorld");
		packager.name("HelloWorld").version("1.0.0").jreDirectoryName("jre").macConfig(macConfig)
				.assetsDir(new File(tempDir, "assets"));
		packager.appFolder = new File(tempDir, "app");
		packager.doCreateAppStructure();
		VelocityUtils.init(packager);
		return packager;
	}

	/**
	 * Renders the JRE bundle's Info.plist as processRuntimeInfoPlistFile() does, prettify included: it parses the
	 * file, so a template that renders broken XML fails here.
	 */
	private String renderRuntimeInfoPlist(MacPackager packager) throws Exception {
		File plist = new File(tempDir, "RuntimeInfo.plist");
		VelocityUtils.render("mac/RuntimeInfo.plist.vtl", plist, packager);
		XMLUtils.prettify(plist);
		return new String(Files.readAllBytes(plist.toPath()), StandardCharsets.UTF_8);
	}

	private Path writeFile(File file) throws Exception {
		Files.createDirectories(file.getParentFile().toPath());
		return Files.write(file.toPath(), file.getName().getBytes(StandardCharsets.UTF_8));
	}

}
