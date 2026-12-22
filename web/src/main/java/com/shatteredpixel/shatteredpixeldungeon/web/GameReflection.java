package com.shatteredpixel.shatteredpixeldungeon.web;

import org.teavm.classlib.ReflectionContext;
import org.teavm.classlib.ReflectionSupplier;
import org.teavm.model.MethodDescriptor;
import org.teavm.model.ValueType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Save files and scene changes need class names and zero-argument constructors.
 * Registering every method of every game class also pulls in the desktop APIs
 * and makes the compiler consider unrelated methods for each reflective call.
 */
public final class GameReflection implements ReflectionSupplier {
	private static final MethodDescriptor NO_ARGS = new MethodDescriptor("<init>", void.class);
	private static final Set<String> MOB_METHODS = Set.of("zap", "getCloser", "onZapComplete", "call");
	private static final String ROOT = "com.shatteredpixel.shatteredpixeldungeon.";

	@Override public boolean isClassFoundByName(ReflectionContext context, String name) {
		return name.startsWith(ROOT) || name.startsWith("com.watabou.");
	}

	@Override public Collection<MethodDescriptor> getAccessibleMethods(ReflectionContext context, String name) {
		if (!isClassFoundByName(context, name)) return List.of();
		var cls = context.getClassSource().get(name);
		if (cls == null) return List.of();
		List<MethodDescriptor> methods = new ArrayList<>();
		if (cls.getMethod(NO_ARGS) != null) methods.add(NO_ARGS);
		// Mob.chooseEnemy inspects these declared method names.
		for (var method : cls.getMethods()) {
			if (MOB_METHODS.contains(method.getName())) methods.add(method.getDescriptor());
		}
		return methods;
	}

	@Override public Collection<String> getAccessibleFields(ReflectionContext context, String name) {
		if (!isClassFoundByName(context, name)) return List.of();
		var cls = context.getClassSource().get(name);
		if (cls == null) return List.of();
		List<String> fields = new ArrayList<>();
		for (var field : cls.getFields()) {
			if (name.startsWith(ROOT + "Assets$") || field.getName().equals("score")
					|| field.getType().equals(ValueType.object(ROOT + "mechanics.Ballistica"))) {
				fields.add(field.getName());
			}
		}
		return fields;
	}
}
