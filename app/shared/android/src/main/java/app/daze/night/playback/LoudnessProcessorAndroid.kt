package app.daze.night.playback

import app.daze.night.playback.audio.AudioBlock

/** Keep Android's block-shaped processor call backed by the shared sample implementation. */
fun LoudnessProcessor.process(block: AudioBlock) = process(block.samples, block.frameCount)
