package dev.lowui.media;

import dev.lowui.LowPaths;
import dev.lowui.LowUIClient;

import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.ReadableByteChannel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.locks.LockSupport;

/**
 * Runs ffmpeg and streams raw RGBA frames out of it on a worker thread.
 * Frames are paced at min(source fps, fps cap) and handed to the render thread with triple buffering.
 */
final class Decoder implements Runnable {
	private final Path ffmpeg;
	private final Path file;
	private final int maxH;
	private final int fpsCap;
	private final boolean still;

	private volatile boolean stop;
	private volatile boolean paused;
	private volatile boolean failed;
	private volatile int width;
	private volatile int height;
	private volatile long lastPoll = System.nanoTime();

	private final Object lock = new Object();
	private ByteBuffer decodeBuf;
	private ByteBuffer readyBuf;
	private ByteBuffer uploadBuf;
	private boolean fresh;

	private Process proc;
	private Thread thread;

	Decoder(Path ffmpeg, Path file, int maxH, int fpsCap) {
		this.ffmpeg = ffmpeg;
		this.file = file;
		this.maxH = maxH;
		this.fpsCap = fpsCap;
		this.still = LowPaths.kindOf(file.getFileName().toString()) == LowPaths.Kind.IMAGE;
	}

	void start() {
		thread = new Thread(this, "LowUI-Decoder");
		thread.setDaemon(true);
		thread.start();
	}

	void stop() {
		stop = true;
		Process p = proc;
		if (p != null) p.destroyForcibly();
		if (thread != null) thread.interrupt();
	}

	void setPaused(boolean p) { paused = p; }
	boolean failed() { return failed; }
	int width() { return width; }
	int height() { return height; }

	/** Render thread: returns the newest frame (RGBA, w*h*4 bytes) or null if nothing new. */
	ByteBuffer pollFrame() {
		lastPoll = System.nanoTime();
		synchronized (lock) {
			if (!fresh) return null;
			ByteBuffer t = uploadBuf;
			uploadBuf = readyBuf;
			readyBuf = t;
			fresh = false;
			uploadBuf.rewind();
			return uploadBuf;
		}
	}

	private void publish() {
		synchronized (lock) {
			ByteBuffer t = readyBuf;
			readyBuf = decodeBuf;
			decodeBuf = t;
			fresh = true;
		}
	}

	@Override
	public void run() {
		try {
			Ffmpeg.Info info = Ffmpeg.probe(ffmpeg, file);
			if (info == null || info.w() <= 0 || info.h() <= 0) {
				LowUIClient.LOG.warn("Could not read video size of {}", file.getFileName());
				failed = true;
				return;
			}
			int ow = info.w();
			int oh = info.h();
			if (oh > maxH) {
				ow = Math.round(ow * (maxH / (float) oh));
				oh = maxH;
			}
			ow = Math.max(2, ow & ~1);
			oh = Math.max(2, oh & ~1);

			float srcFps = info.fps() > 0f ? info.fps() : 30f;
			float fps = still ? 1f : Math.min(srcFps, fpsCap);
			long frameNs = (long) (1_000_000_000.0 / fps);

			int size = ow * oh * 4;
			decodeBuf = ByteBuffer.allocateDirect(size);
			readyBuf = ByteBuffer.allocateDirect(size);
			uploadBuf = ByteBuffer.allocateDirect(size);
			height = oh;
			width = ow; // written last: render thread reads width first

			String vf = "scale=" + ow + ":" + oh + ":flags=lanczos";
			if (!still) vf += ",fps=" + String.format(Locale.ROOT, "%.3f", fps);

			while (!stop) {
				List<String> cmd = new ArrayList<>(List.of(ffmpeg.toString(),
						"-hide_banner", "-loglevel", "error", "-nostdin"));
				if (!still) cmd.addAll(List.of("-stream_loop", "-1"));
				cmd.addAll(List.of("-i", file.toString(), "-an", "-sn", "-dn",
						"-vf", vf, "-pix_fmt", "rgba"));
				if (still) cmd.addAll(List.of("-frames:v", "1"));
				cmd.addAll(List.of("-f", "rawvideo", "-"));

				proc = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
				ReadableByteChannel ch = Channels.newChannel(proc.getInputStream());

				long t0 = System.nanoTime();
				long n = 0;
				boolean gotAny = false;

				while (!stop) {
					decodeBuf.clear();
					boolean eof = false;
					while (decodeBuf.hasRemaining()) {
						if (ch.read(decodeBuf) < 0) {
							eof = true;
							break;
						}
					}
					if (eof) break;
					gotAny = true;

					// pause + idle (nobody is drawing us) handling
					boolean waited = false;
					while (!stop && !still && (paused || (n > 0 && System.nanoTime() - lastPoll > 1_500_000_000L))) {
						Thread.sleep(40);
						waited = true;
					}
					if (waited) {
						t0 = System.nanoTime();
						n = 0;
					}

					// pace to the target frame time
					long target = t0 + n * frameNs;
					long now = System.nanoTime();
					while (target > now && !stop) {
						LockSupport.parkNanos(target - now);
						now = System.nanoTime();
					}
					if (now - target > 250_000_000L) {
						t0 = now;
						n = 0;
					}
					publish();
					n++;
					if (still) break;
				}
				Process p = proc;
				if (p != null) p.destroyForcibly();
				if (still || stop) break;
				if (!gotAny) {
					failed = true;
					break;
				}
			}
		} catch (InterruptedException ignored) {
			// stopping
		} catch (Throwable t) {
			failed = true;
			LowUIClient.LOG.warn("Decoder crashed", t);
		}
	}
}
