package dev.lowui.media;

import dev.lowui.LowUIClient;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.InputStream;
import java.nio.file.Path;

/**
 * Decodes any audio with ffmpeg to 48 kHz / 16-bit / stereo PCM and plays it through javax.sound.
 * Loops forever, supports live volume, mute, pause and a soft fade-in.
 */
final class AudioPlayer implements Runnable {
	private static final float RATE = 48000f;

	private final Path ffmpeg;
	private final Path file;
	private volatile int volume;
	private volatile boolean muted;
	private volatile boolean paused;
	private volatile boolean stop;
	private Process proc;
	private Thread thread;

	AudioPlayer(Path ffmpeg, Path file, int volume) {
		this.ffmpeg = ffmpeg;
		this.file = file;
		this.volume = volume;
	}

	void start() {
		thread = new Thread(this, "LowUI-Audio");
		thread.setDaemon(true);
		thread.start();
	}

	void stop() {
		stop = true;
		Process p = proc;
		if (p != null) p.destroyForcibly();
		if (thread != null) thread.interrupt();
	}

	void setVolume(int v) { volume = Math.max(0, Math.min(100, v)); }
	void setMuted(boolean m) { muted = m; }
	void setPaused(boolean p) { paused = p; }

	@Override
	public void run() {
		SourceDataLine line = null;
		try {
			AudioFormat fmt = new AudioFormat(RATE, 16, 2, true, false);
			line = AudioSystem.getSourceDataLine(fmt);
			line.open(fmt, (int) (RATE * 4 * 0.25f)); // 250 ms buffer
			line.start();

			byte[] buf = new byte[8192];
			long framesPlayed = 0;
			final long fadeFrames = (long) (RATE * 1.5f);
			boolean wasPaused = false;

			while (!stop) {
				proc = new ProcessBuilder(ffmpeg.toString(), "-hide_banner", "-loglevel", "error", "-nostdin",
						"-i", file.toString(), "-vn", "-sn", "-dn",
						"-f", "s16le", "-ar", "48000", "-ac", "2", "-")
						.redirectError(ProcessBuilder.Redirect.DISCARD).start();
				InputStream in = proc.getInputStream();
				long bytesThisRun = 0;

				int len;
				while (!stop && (len = in.readNBytes(buf, 0, buf.length)) > 0) {
					len -= len % 4; // whole stereo frames only
					if (len <= 0) break;
					bytesThisRun += len;

					while (paused && !stop) {
						if (!wasPaused) {
							line.stop();
							wasPaused = true;
						}
						Thread.sleep(40);
					}
					if (wasPaused) {
						line.start();
						wasPaused = false;
					}

					float v = muted ? 0f : volume / 100f;
					float gain = v * v; // perceptual-ish curve
					for (int i = 0; i < len; i += 4) {
						float fade = framesPlayed >= fadeFrames ? 1f : framesPlayed / (float) fadeFrames;
						float g = gain * fade;
						framesPlayed++;
						for (int c = 0; c < 2; c++) {
							int o = i + c * 2;
							int s = (short) ((buf[o] & 0xFF) | (buf[o + 1] << 8));
							s = Math.round(s * g);
							if (s > 32767) s = 32767;
							if (s < -32768) s = -32768;
							buf[o] = (byte) s;
							buf[o + 1] = (byte) (s >> 8);
						}
					}
					line.write(buf, 0, len);
				}
				Process p = proc;
				if (p != null) p.destroyForcibly();
				if (bytesThisRun == 0) break; // no audio stream in this file: do not spin
			}
		} catch (InterruptedException ignored) {
			// stopping
		} catch (Throwable t) {
			LowUIClient.LOG.warn("Audio playback failed", t);
		} finally {
			if (line != null) {
				try {
					line.stop();
					line.close();
				} catch (Throwable ignored) {
				}
			}
		}
	}
}
