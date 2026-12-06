package dev.lowui.media;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lowui.LowUIClient;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.lwjgl.system.MemoryUtil;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.function.Supplier;

/**
 * Texture plumbing. Minecraft's texture classes changed several times (1.21.4 -> 26.x), so the few
 * calls that moved around are resolved by reflection with fallbacks instead of being hard-linked.
 */
final class Compat {
	private Compat() {}

	private static Method pointerMethod;
	private static boolean pointerTried;
	private static MethodHandle setPixel;
	private static boolean setPixelIsArgb;
	private static boolean setPixelTried;

	@SuppressWarnings("unchecked")
	static DynamicTexture newDynamicTexture(String label, int w, int h) throws Exception {
		Constructor<?> threeArg = null;
		for (Constructor<?> k : DynamicTexture.class.getConstructors()) {
			Class<?>[] p = k.getParameterTypes();
			if (p.length == 4 && p[1] == int.class && p[2] == int.class && p[3] == boolean.class) {
				if (p[0] == String.class) return (DynamicTexture) k.newInstance(label, w, h, false);
				if (Supplier.class.isAssignableFrom(p[0])) {
					Supplier<String> s = () -> label;
					return (DynamicTexture) k.newInstance(s, w, h, false);
				}
			}
			if (p.length == 3 && p[0] == int.class && p[1] == int.class && p[2] == boolean.class) threeArg = k;
		}
		if (threeArg != null) return (DynamicTexture) threeArg.newInstance(w, h, false);
		throw new NoSuchMethodException("No usable DynamicTexture constructor");
	}

	static NativeImage pixels(DynamicTexture t) throws Exception {
		for (String name : new String[] {"getPixels", "getImage"}) {
			try {
				Method m = DynamicTexture.class.getMethod(name);
				return (NativeImage) m.invoke(t);
			} catch (NoSuchMethodException ignored) {
			}
		}
		throw new NoSuchMethodException("DynamicTexture pixel accessor not found");
	}

	/** Best effort: bilinear filtering so scaled video does not look blocky. Silently skipped if unsupported. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	static void tryLinear(DynamicTexture t) {
		try {
			for (Method m : t.getClass().getMethods()) {
				Class<?>[] p = m.getParameterTypes();
				if (m.getName().equals("setFilter") && p.length == 2 && p[0] == boolean.class && p[1] == boolean.class) {
					m.invoke(t, true, false);
					return;
				}
				if (m.getName().equals("setTextureFilter") && p.length == 2 && p[0].isEnum() && p[1] == boolean.class) {
					Object linear = Enum.valueOf((Class) p[0], "LINEAR");
					m.invoke(t, linear, false);
					return;
				}
			}
		} catch (Throwable ignored) {
		}
	}

	/** Copies RGBA bytes (w*h*4) into the NativeImage. */
	static void copy(ByteBuffer src, NativeImage img, int w, int h) throws Throwable {
		if (!pointerTried) {
			pointerTried = true;
			try {
				pointerMethod = NativeImage.class.getMethod("getPointer");
			} catch (NoSuchMethodException e) {
				pointerMethod = null;
			}
		}
		if (pointerMethod != null) {
			long dst = (long) pointerMethod.invoke(img);
			MemoryUtil.memCopy(MemoryUtil.memAddress(src), dst, (long) w * h * 4L);
			return;
		}
		slowCopy(src, img, w, h);
	}

	private static void slowCopy(ByteBuffer src, NativeImage img, int w, int h) throws Throwable {
		if (!setPixelTried) {
			setPixelTried = true;
			MethodHandles.Lookup lk = MethodHandles.publicLookup();
			for (String name : new String[] {"setPixelABGR", "setPixel"}) {
				try {
					Method m = NativeImage.class.getMethod(name, int.class, int.class, int.class);
					setPixel = lk.unreflect(m);
					setPixelIsArgb = name.equals("setPixel");
					break;
				} catch (NoSuchMethodException ignored) {
				}
			}
			if (setPixel == null) LowUIClient.LOG.error("NativeImage has no usable pixel setter");
		}
		if (setPixel == null) return;
		IntBuffer ib = src.duplicate().order(ByteOrder.nativeOrder()).asIntBuffer();
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				int abgr = ib.get(y * w + x);
				int v = abgr;
				if (setPixelIsArgb) {
					v = (abgr & 0xFF00FF00) | ((abgr & 0xFF) << 16) | ((abgr >> 16) & 0xFF);
				}
				setPixel.invoke(img, x, y, v);
			}
		}
	}
}
