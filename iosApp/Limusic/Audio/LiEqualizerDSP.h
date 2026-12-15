/* SPDX-License-Identifier: GPL-3.0-only
 * Ported from the extremofr4n/limusic-ios fork of this project, with thanks to Francisco.
 * Ten-band peaking filters follow Limusic Android EqualizerAudioProcessor and RBJ's cookbook.
 */
#ifndef LI_EQUALIZER_DSP_H
#define LI_EQUALIZER_DSP_H
#include <stddef.h>
#include <stdint.h>
typedef struct LiEqualizerDSP LiEqualizerDSP;
LiEqualizerDSP *LiEQCreate(void);
void LiEQRetain(LiEqualizerDSP *dsp);
void LiEQRelease(LiEqualizerDSP *dsp);
void LiEQConfigure(LiEqualizerDSP *dsp, const double gains[10], double preamp);
int LiEQPrepare(LiEqualizerDSP *dsp, double rate, unsigned channels);
void LiEQReset(LiEqualizerDSP *dsp);
float LiEQSample(LiEqualizerDSP *dsp, float value, unsigned channel);
void LiEQBeginBuffer(LiEqualizerDSP *dsp);
void LiEQCountFrames(LiEqualizerDSP *dsp, uint64_t frames);
uint64_t LiEQFrames(LiEqualizerDSP *dsp);
int LiEQStatus(LiEqualizerDSP *dsp);
void LiEQSetUnsupported(LiEqualizerDSP *dsp);
#endif
