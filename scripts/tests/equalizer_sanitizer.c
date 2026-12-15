/* SPDX-License-Identifier: GPL-3.0-only */
#include "LiEqualizerDSP.h"
#include <assert.h>
#include <math.h>
int main(void) {
    LiEqualizerDSP *d=LiEQCreate(); assert(d); LiEQRetain(d); LiEQRelease(d);
    assert(LiEQPrepare(d,48000,8));
    for(int curve=0;curve<20;curve++) {
        double gains[10]; for(int b=0;b<10;b++) gains[b]=((b+curve)%2)?60:-60;
        LiEQConfigure(d,gains,curve%2?40:-40); LiEQBeginBuffer(d);
        for(int frame=0;frame<2000;frame++) for(unsigned c=0;c<8;c++) {
            float sample=LiEQSample(d,(float)sin(frame*.1+c),c);
            assert(isfinite(sample) && sample>=-1 && sample<=1);
        }
        LiEQCountFrames(d,2000);
    }
    assert(LiEQFrames(d)==40000); assert(!LiEQPrepare(d,48000,9));
    assert(LiEQStatus(d)==-1); LiEQRelease(d); return 0;
}
