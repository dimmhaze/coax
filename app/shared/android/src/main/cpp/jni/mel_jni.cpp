/*
 * Ported from Orchard (https://github.com/SFG5453/Orchard).
 *
 * Copyright (C) 2026 SFG545 (original Orchard implementation)
 * Copyright (C) 2026 Night in app (Daze adaptation)
 *
 * Orchard's original source is licensed under the GNU Affero General Public
 * License, version 3 or later. Per AGPLv3 section 13, this file is combined
 * here into Daze -- a work licensed under the GNU General Public
 * License, version 3 or later -- and remains itself governed by the AGPLv3
 * as part of that combination.
 *
 * This program is distributed in the hope that it will be useful, but
 * WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU Affero
 * General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */

#include <jni.h>

#include <vector>

#include "analyzer/mel_spectrogram.h"
#include "analyzer/resampler.h"

extern "C" {

JNIEXPORT jfloatArray JNICALL
Java_app_daze_night_playback_smart_MelSpectrogram_nativeResample(
    JNIEnv* env,
    jclass,
    jfloatArray samples,
    jdouble input_rate,
    jdouble output_rate) {
  if (samples == nullptr) return nullptr;
  const jsize count = env->GetArrayLength(samples);
  std::vector<float> input(static_cast<size_t>(count));
  if (count > 0) {
    env->GetFloatArrayRegion(samples, 0, count, input.data());
  }

  const std::vector<float> resampled =
      daze::smart::Resample(input, input_rate, output_rate);

  const jsize produced = static_cast<jsize>(resampled.size());
  jfloatArray result = env->NewFloatArray(produced);
  if (result == nullptr) {
    return nullptr;
  }
  if (produced > 0) {
    env->SetFloatArrayRegion(result, 0, produced, resampled.data());
  }
  return result;
}

JNIEXPORT jfloatArray JNICALL
Java_app_daze_night_playback_smart_MelSpectrogram_nativeCompute(
    JNIEnv* env,
    jclass,
    jfloatArray samples,
    jdouble sample_rate) {
  if (samples == nullptr) return nullptr;
  const jsize count = env->GetArrayLength(samples);
  std::vector<float> input(static_cast<size_t>(count));
  if (count > 0) {
    env->GetFloatArrayRegion(samples, 0, count, input.data());
  }

  const daze::smart::BeatSpectrogram spectrogram =
      daze::smart::ComputeBeatSpectrogram(input, sample_rate);

  const jsize produced = static_cast<jsize>(spectrogram.values.size());
  jfloatArray result = env->NewFloatArray(produced);
  if (result == nullptr) {
    return nullptr;
  }
  if (produced > 0) {
    env->SetFloatArrayRegion(result, 0, produced, spectrogram.values.data());
  }
  return result;
}

JNIEXPORT jint JNICALL
Java_app_daze_night_playback_smart_MelSpectrogram_nativeMelCount(
    JNIEnv*,
    jclass) {
  return static_cast<jint>(daze::smart::kBeatSpectrogramMels);
}

JNIEXPORT jdouble JNICALL
Java_app_daze_night_playback_smart_MelSpectrogram_nativeSampleRate(
    JNIEnv*,
    jclass) {
  return daze::smart::kBeatSpectrogramSampleRate;
}

JNIEXPORT jint JNICALL
Java_app_daze_night_playback_smart_MelSpectrogram_nativeHop(
    JNIEnv*,
    jclass) {
  return static_cast<jint>(daze::smart::kBeatSpectrogramHop);
}

}
