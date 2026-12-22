/*
 * Magic Ling Pixel Dungeon
 * Web (TeaVM) build entry point.
 *
 * Compiles the game to JavaScript with TeaVM via the gdx-teavm
 * backend, then applies the same output patches the reference web port uses
 * (constructor aliases for the TeaVM simple-constructor table, and a pagehide
 * listener guard).
 */

package com.shatteredpixel.shatteredpixeldungeon.web;

import com.github.xpenatan.gdx.teavm.backends.shared.config.AssetFileHandle;
import com.github.xpenatan.gdx.teavm.backends.shared.config.compiler.TeaCompiler;
import com.github.xpenatan.gdx.teavm.backends.shared.config.reflection.DefaultReflectionListener;
import com.github.xpenatan.gdx.teavm.backends.web.config.backend.WebBackend;

import org.teavm.vm.TeaVMOptimizationLevel;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class BuildWeb {

	private static final File OUTPUT_DIR = new File("web/build/dist");

	public static final Set<String> savedTypes = new java.util.TreeSet<>();

	private static void registerSaveTypes() throws Exception {
		Class<?> root = com.shatteredpixel.shatteredpixeldungeon.Dungeon.class;
		Class<?> serializable = com.watabou.utils.Bundlable.class;
		File core = new File(root.getProtectionDomain().getCodeSource().getLocation().toURI());
		try (java.util.jar.JarFile jar = new java.util.jar.JarFile(core)) {
			for (var entries = jar.entries(); entries.hasMoreElements();) {
				String path = entries.nextElement().getName();
				if (!path.endsWith(".class") || !path.startsWith("com/shatteredpixel/")) continue;
				String name = path.substring(0, path.length()-6).replace('/', '.');
				Class<?> type = Class.forName(name, false, root.getClassLoader());
				if (java.lang.reflect.Modifier.isAbstract(type.getModifiers()) || !serializable.isAssignableFrom(type)) continue;
				try {
					type.getDeclaredConstructor();
					savedTypes.add(name);
				} catch (NoSuchMethodException ignored) {
					// Non-static nested classes require an enclosing instance.
				}
			}
		}
		if (savedTypes.isEmpty()) throw new IllegalStateException("Missing save classes");
		System.out.println("Registered " + savedTypes.size() + " save classes");
	}

	public static void main(String[] args) throws Exception {
		registerSaveTypes();
		boolean runAfterBuild = args.length > 0 && "run".equals(args[0]);

		WebBackend backend = new WebBackend()
				.setHtmlTitle("枪火像素地牢")
				.setHtmlWidth(1280)
				.setHtmlHeight(720)
				.setJettyPort(8080)
				.setStartJettyAfterBuild(false);

		new TeaCompiler(backend)
				.addAssets(new AssetFileHandle("web/build/assets"))
				.setMainClass(WebLauncher.class.getName())
				.setOutputName("app")
				.setOptimizationLevel(TeaVMOptimizationLevel.SIMPLE)
				.setObfuscated(false)
				.setMinHeapSize(64 * 1024 * 1024)
				.setMaxHeapSize(512 * 1024 * 1024)
				.setMinDirectBuffersSize(64 * 1024 * 1024)
				.setReflectionListener(new DefaultReflectionListener())
				.build(OUTPUT_DIR);

		patchTeaVmOutput();
		if (runAfterBuild) backend.startJetty(8080, new File(OUTPUT_DIR, "webapp").getAbsolutePath());
	}

	// Use the same libGDX escape handling and per-file fallback as I18NBundle.
	private static void compileChinese(java.nio.file.Path assets, java.util.List<String> manifest) throws IOException {
		var merged = new java.util.TreeMap<String,String>();
		for (String base : com.shatteredpixel.shatteredpixeldungeon.messages.Messages.BundleFiles.paths) {
			for (String suffix : new String[]{"_zh.properties", ".properties"}) {
				var path = assets.resolve(base + suffix);
				if (!Files.isRegularFile(path)) continue;
				var values = new com.badlogic.gdx.utils.ObjectMap<String,String>();
				try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
					com.badlogic.gdx.utils.PropertiesUtils.load(values, reader);
				}
				for (var entry : values) merged.putIfAbsent(entry.key, entry.value);
			}
		}
		if (merged.isEmpty()) throw new IllegalStateException("Missing Chinese text");
		var out = assets.resolve("zh.json");
		Files.writeString(out, new org.json.JSONObject(merged).toString(), StandardCharsets.UTF_8);
		var verified = new org.json.JSONObject(Files.readString(out, StandardCharsets.UTF_8));
		for (var entry : merged.entrySet())
			if (!entry.getValue().equals(verified.getString(entry.getKey()))) throw new IllegalStateException(entry.getKey());
		System.out.println("Checked " + merged.size() + " dictionary entries");
		manifest.removeIf(line -> line.contains("_zh.properties:"));
		manifest.add("i:b:/zh.json:" + Files.size(out) + ":1");
	}

	private static void patchTeaVmOutput() {
		File appJs = new File(OUTPUT_DIR, "webapp/app.js");
		try {
			String source = Files.readString(appJs.toPath(), StandardCharsets.UTF_8);
			String original = source;
			// The backend waits 60 frames twice, even on slow displays. Wait for
			// the actual asynchronous decoder and font runtime instead.
			String waitFrames = "Long_gt($this.$graphics.$frameId, Long_fromInt(60))";
			if (!source.contains(waitFrames)) throw new IllegalStateException("WebApplication frame gate changed");
			source = source.replace(waitFrames,
					"Long_gt($this.$graphics.$frameId, Long_fromInt(1)) && window.Gdx && " +
					"typeof window.Gdx._malloc === 'function' && window.Module && typeof window.Module._malloc === 'function'");
			source = source.replace("Error.stackTraceLimit = Infinity;", "Error.stackTraceLimit = 32;");
			// WebInput already subtracts the canvas offset. Match the drawable area to
			// the safe viewport, keeping one input pixel equal to one canvas pixel.
			for (String axis : new String[]{"Width", "Height"}) {
				String pattern = "return \\$this\\.\\$window\\d*\\.inner" + axis + ";";
				String next = source.replaceAll(pattern, "return window.gameViewport." + axis.toLowerCase(java.util.Locale.ROOT) + ";");
				if (next.equals(source)) throw new IllegalStateException("WebWindow size hook missing: " + axis);
				source = next;
			}
			for (String name : new String[]{"lighting.js", "host.js", "legal.js", "rewarded-ads.js", "app-icon.png"}) {
				Files.copy(new File("web/src/main/resources/webapp", name).toPath(),
					appJs.toPath().resolveSibling(name), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
			var assets = OUTPUT_DIR.toPath().resolve("webapp/assets");
			var manifest = assets.resolve("preload.txt");
			var initial = Files.readAllLines(manifest, StandardCharsets.UTF_8);
			initial.removeIf(line -> line.startsWith("i:b:/music/") || line.contains(".aseprite:"));
			compileChinese(assets, initial);
			// Separate optional translations. Default and simplified Chinese are
			// always present, including fallback keys for incomplete translations.
			var locales = new HashMap<String,java.util.List<String>>();
			var pattern = java.util.regex.Pattern.compile("/[^/]+_([a-z-]+)\\.properties:");
			initial.removeIf(line -> {
				var match = pattern.matcher(line);
				if (!match.find() || match.group(1).equals("zh")) return false;
				locales.computeIfAbsent(match.group(1), k -> new java.util.ArrayList<>()).add(line);
				return true;
			});
			for (var pair : locales.entrySet()) {
				Files.writeString(assets.resolve("lang-" + pair.getKey() + ".txt"), String.join("\n", pair.getValue()) + "\n", StandardCharsets.UTF_8);
			}
			for (String line : initial) {
				if (!line.startsWith("i:b:/splashes/")) continue;
				String alternate = "i:b:/hd" + line.split(":")[2].replace(".jpg", ".png") + ":";
				if (initial.stream().noneMatch(entry -> entry.startsWith(alternate)))
					throw new IllegalStateException("Missing web splash for " + line);
			}
			initial.removeIf(line -> line.startsWith("i:b:/splashes/"));
			Files.writeString(manifest, String.join("\n", initial) + "\n", StandardCharsets.UTF_8);
			// Keep the same 23 KB title atlas on every device.
			initial.removeIf(line -> line.startsWith("i:b:/hd/") && !line.startsWith("i:b:/hd/interfaces/banners.png:")
					&& !line.startsWith("i:b:/hd/splashes/"));
			Files.writeString(assets.resolve("preload-low.txt"), String.join("\n", initial) + "\n", StandardCharsets.UTF_8);
			Set<String> definitions = new HashSet<>();
			var assignments = java.util.regex.Pattern.compile("(?<![a-zA-Z0-9_$])([a-zA-Z_$][a-zA-Z0-9_$]*) =").matcher(source);
			while (assignments.find()) definitions.add(assignments.group(1));

			Map<String, String> simpleConstructors = readSimpleConstructors(source);
			HashMap<String, String> resolvedConstructors = new HashMap<>();
			LinkedHashMap<String, String> aliases = new LinkedHashMap<>();
			for (Map.Entry<String, String> entry : simpleConstructors.entrySet()) {
				String classSymbol = entry.getKey();
				String constructorSymbol = entry.getValue();
				if (!definitions.contains(constructorSymbol)) {
					aliases.put(constructorSymbol, resolveConstructorTarget(
							classSymbol, source, definitions, simpleConstructors, resolvedConstructors, new HashSet<>()));
				}
			}

			if (!aliases.isEmpty()) {
				String marker = "$rt_simpleConstructors([";
				int markerIndex = source.indexOf(marker);
				if (markerIndex < 0) {
					throw new IllegalStateException("Unable to find TeaVM simple constructor table");
				}
				source = source.substring(0, markerIndex) + buildConstructorAliases(aliases)
						+ source.substring(markerIndex);
			}

			// backend-web clears its listener on pagehide, then visibilitychange
			// tries to pause it again. Guard that generated second callback.
			// Synchronous TeaVM output calls the listener directly. Match the
			// visibility handler only, leaving pagehide's dispose path intact.
			source = source.replaceAll(
					"(?m)^(\\h*)(\\$state = \\$rt_str\\(\\((\\$this\\.\\$this\\$\\d+)\\.\\$window\\d*\\.\\$getDocument\\(\\)\\)\\.visibilityState\\);)",
					"$1if ($3.\\$curListener == null) return;\n$1$2");
			source = source.replaceAll(
					"(var\\$1 = var\\$1\\.\\$this\\$\\d+\\.\\$curListener;\\n\\s+)(\\$ptr = 7;)",
					"$1if (var\\$1 === null) return;\n        $2");

			if (!source.equals(original)) {
				Files.writeString(appJs.toPath(), source, StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			throw new RuntimeException("Unable to patch TeaVM output", e);
		}
	}

	private static Map<String, String> readSimpleConstructors(String source) {
		String marker = "$rt_simpleConstructors([";
		int start = source.indexOf(marker);
		if (start < 0) {
			throw new IllegalStateException("Unable to find TeaVM simple constructor table");
		}
		start += marker.length();
		int end = source.indexOf("]);", start);
		if (end < 0) {
			throw new IllegalStateException("Unable to find end of TeaVM simple constructor table");
		}

		LinkedHashMap<String, String> constructors = new LinkedHashMap<>();
		String[] tokens = source.substring(start, end).split(",");
		for (int i = 0; i + 1 < tokens.length; i += 2) {
			constructors.put(tokens[i].trim(), tokens[i + 1].trim());
		}
		return constructors;
	}


	private static String resolveConstructorTarget(String classSymbol, String source, Set<String> definitions,
			Map<String, String> simpleConstructors, Map<String, String> resolvedConstructors,
			Set<String> visiting) {
		if (classSymbol == null || classSymbol.isEmpty() || "jl_Object".equals(classSymbol)) {
			return "jl_Object__init_0";
		}
		String memoized = resolvedConstructors.get(classSymbol);
		if (memoized != null) {
			return memoized;
		}

		String listedConstructor = simpleConstructors.get(classSymbol);
		if (listedConstructor != null && definitions.contains(listedConstructor)) {
			resolvedConstructors.put(classSymbol, listedConstructor);
			return listedConstructor;
		}

		String conventionalConstructor = classSymbol + "__init_";
		if (definitions.contains(conventionalConstructor)) {
			resolvedConstructors.put(classSymbol, conventionalConstructor);
			return conventionalConstructor;
		}

		if (!visiting.add(classSymbol)) {
			return "jl_Object__init_0";
		}
		String parentSymbol = findParentSymbol(source, classSymbol);
		String target = resolveConstructorTarget(parentSymbol, source, definitions, simpleConstructors, resolvedConstructors, visiting);
		visiting.remove(classSymbol);
		resolvedConstructors.put(classSymbol, target);
		return target;
	}

	private static String findParentSymbol(String source, String classSymbol) {
		int start = source.indexOf(classSymbol + ", \"");
		if (start < 0) {
			return "jl_Object";
		}
		int end = source.indexOf('\n', start);
		if (end < 0) {
			end = source.length();
		}
		String[] fields = source.substring(start, end).split(",", 5);
		if (fields.length < 4) {
			return "jl_Object";
		}
		return fields[3].trim();
	}

	private static String buildConstructorAliases(Map<String, String> aliases) {
		StringBuilder builder = new StringBuilder();
		builder.append("let ");
		boolean first = true;
		for (Map.Entry<String, String> alias : aliases.entrySet()) {
			if (!first) {
				builder.append(",\n");
			}
			builder.append(alias.getKey()).append(" = ").append(alias.getValue());
			first = false;
		}
		builder.append(";\n");
		return builder.toString();
	}

}
