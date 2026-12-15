// SPDX-License-Identifier: GPL-3.0-only
// Ported from the extremofr4n/limusic-ios fork of this project, with thanks to Francisco.
#import "LiAudioEqualizer.h"
#import "LiEqualizerDSP.h"
#import <MediaToolbox/MediaToolbox.h>
#import <AudioToolbox/AudioToolbox.h>
#import <objc/runtime.h>
#import <math.h>
#import <stdlib.h>

typedef struct {
    LiEqualizerDSP *dsp;
    AudioStreamBasicDescription format;
} LiTapContext;
static void TapInit(MTAudioProcessingTapRef tap,void *info,void **storage) { *storage=info; }
static void TapFinalize(MTAudioProcessingTapRef tap) {
    LiTapContext *c=MTAudioProcessingTapGetStorage(tap); LiEQRelease(c->dsp); free(c);
}
static void TapPrepare(MTAudioProcessingTapRef tap,CMItemCount maxFrames,const AudioStreamBasicDescription *f) {
    LiTapContext *c=MTAudioProcessingTapGetStorage(tap); c->format=*f;
    BOOL pcm=f->mFormatID==kAudioFormatLinearPCM;
    BOOL supported=(f->mFormatFlags & kAudioFormatFlagIsFloat) ? f->mBitsPerChannel==32 :
        (f->mFormatFlags & kAudioFormatFlagIsSignedInteger) && f->mBitsPerChannel==16;
    if(!pcm || !supported || (f->mFormatFlags & kAudioFormatFlagIsBigEndian) ||
       !LiEQPrepare(c->dsp,f->mSampleRate,f->mChannelsPerFrame)) LiEQSetUnsupported(c->dsp);
}
static void TapUnprepare(MTAudioProcessingTapRef tap) { LiEQReset(((LiTapContext *)MTAudioProcessingTapGetStorage(tap))->dsp); }
static void TapProcess(MTAudioProcessingTapRef tap,CMItemCount frames,MTAudioProcessingTapFlags flags,
                      AudioBufferList *buffers,CMItemCount *produced,MTAudioProcessingTapFlags *outFlags) {
    OSStatus status=MTAudioProcessingTapGetSourceAudio(tap,frames,buffers,outFlags,NULL,produced);
    LiTapContext *c=MTAudioProcessingTapGetStorage(tap);
    if(status || LiEQStatus(c->dsp)<0) { if(status) { *produced=0; LiEQSetUnsupported(c->dsp); } return; }
    if((flags | *outFlags) & kMTAudioProcessingTapFlag_StartOfStream) LiEQReset(c->dsp);
    LiEQBeginBuffer(c->dsp);
    BOOL isFloat=(c->format.mFormatFlags & kAudioFormatFlagIsFloat)!=0;
    unsigned totalChannels=0;
    for(unsigned b=0;b<buffers->mNumberBuffers;b++) {
        AudioBuffer *buffer=&buffers->mBuffers[b]; unsigned channels=buffer->mNumberChannels;
        size_t samples=(size_t)*produced*channels, width=isFloat?sizeof(float):sizeof(int16_t);
        if(!channels || !buffer->mData || samples>buffer->mDataByteSize/width || totalChannels+channels>8) {
            LiEQSetUnsupported(c->dsp); return;
        }
        totalChannels+=channels;
    }
    if(totalChannels!=c->format.mChannelsPerFrame) { LiEQSetUnsupported(c->dsp); return; }
    for(CMItemCount frame=0;frame<*produced;frame++) {
        unsigned firstChannel=0;
        for(unsigned b=0;b<buffers->mNumberBuffers;b++) {
            AudioBuffer *buffer=&buffers->mBuffers[b];
            for(unsigned channel=0;channel<buffer->mNumberChannels;channel++) {
                size_t sample=(size_t)frame*buffer->mNumberChannels+channel;
                if(isFloat) ((float *)buffer->mData)[sample]=LiEQSample(c->dsp,((float *)buffer->mData)[sample],firstChannel+channel);
                else {
                    float value=((int16_t *)buffer->mData)[sample]/32768.0f;
                    double scaled=LiEQSample(c->dsp,value,firstChannel+channel)*32768.0;
                    ((int16_t *)buffer->mData)[sample]=(int16_t)fmax(-32768,fmin(32767,scaled));
                }
            }
            firstChannel+=buffer->mNumberChannels;
        }
    }
    LiEQCountFrames(c->dsp,(uint64_t)*produced);
}

static char association;
@interface LiAudioEqualizer ()
@property(nonatomic,weak) AVPlayerItem *item;
@property(nonatomic,copy) void (^callback)(NSString *);
@property(nonatomic,strong) NSTimer *watchdog;
@property(nonatomic) BOOL loading;
@property(nonatomic) BOOL flatRequested;
@end
@implementation LiAudioEqualizer {
    LiEqualizerDSP *_dsp;
    uint64_t _lastFrames;
    double _lastPosition, _withoutProcessing;
    BOOL _reported;
}
- (instancetype)init { if((self=[super init])) _dsp=LiEQCreate(); return self; }
- (void)dealloc { [_watchdog invalidate]; LiEQRelease(_dsp); }
+ (unsigned long long)processedFramesForItem:(AVPlayerItem *)item {
    LiAudioEqualizer *processor=objc_getAssociatedObject(item,&association);
    return processor?LiEQFrames(processor->_dsp):0;
}
+ (void)detachItem:(AVPlayerItem *)item {
    NSAssert(NSThread.isMainThread,@"EQ ownership must run on main");
    LiAudioEqualizer *old=objc_getAssociatedObject(item,&association);
    [old.watchdog invalidate]; old.watchdog=nil; old.callback=nil;
    item.audioMix=nil; objc_setAssociatedObject(item,&association,nil,OBJC_ASSOCIATION_RETAIN_NONATOMIC);
}
+ (void)applyToItem:(AVPlayerItem *)item bands:(NSString *)csv preamp:(double)preamp callback:(void (^)(NSString *))callback {
    if(!NSThread.isMainThread) {
        dispatch_async(dispatch_get_main_queue(),^{ [self applyToItem:item bands:csv preamp:preamp callback:callback]; }); return;
    }
    NSArray<NSString *> *parts=[csv componentsSeparatedByString:@","]; double gains[10]={0};
    BOOL flat=preamp==0;
    for(int b=0;b<10;b++) { gains[b]=b<parts.count?parts[b].doubleValue:0; if(gains[b]!=0) flat=NO; }
    LiAudioEqualizer *existing=objc_getAssociatedObject(item,&association);
    if(flat) {
        if(existing && item.audioMix) {
            LiEQConfigure(existing->_dsp,gains,preamp); existing.flatRequested=YES;
            [existing.watchdog invalidate]; existing.watchdog=nil;
            dispatch_after(dispatch_time(DISPATCH_TIME_NOW,100*NSEC_PER_MSEC),dispatch_get_main_queue(),^{
                if(objc_getAssociatedObject(item,&association)==existing && existing.flatRequested) [self detachItem:item];
            });
        } else [self detachItem:item];
        callback(nil); return;
    }
    if(existing && !existing.flatRequested && !existing->_reported && LiEQStatus(existing->_dsp)>=0 &&
       (item.audioMix || existing.loading)) {
        LiEQConfigure(existing->_dsp,gains,preamp); existing.callback=callback;
        if(!existing.loading) callback(nil);
        return;
    }
    if(existing) [self detachItem:item];
    LiAudioEqualizer *processor=[LiAudioEqualizer new]; processor.item=item;
    processor.callback=callback; processor.loading=YES;
    if(!processor->_dsp) { callback(@"Equalizer cannot initialize lock-free audio processing."); return; }
    LiEQConfigure(processor->_dsp,gains,preamp);
    objc_setAssociatedObject(item,&association,processor,OBJC_ASSOCIATION_RETAIN_NONATOMIC);
    __weak AVPlayerItem *weakItem=item;
    AVAsset *asset=item.asset;
    [asset loadValuesAsynchronouslyForKeys:@[@"tracks"] completionHandler:^{
        NSError *error=nil;
        AVKeyValueStatus loaded=[asset statusOfValueForKey:@"tracks" error:&error];
        NSArray<AVAssetTrack *> *tracks=loaded==AVKeyValueStatusLoaded?[asset tracksWithMediaType:AVMediaTypeAudio]:nil;
        dispatch_async(dispatch_get_main_queue(),^{
            AVPlayerItem *current=weakItem;
            if(!current || objc_getAssociatedObject(current,&association)!=processor) return;
            if(tracks.count!=1) { processor.loading=NO; processor.callback(@"Equalizer requires a supported single audio track for this asset."); return; }
            LiTapContext *context=calloc(1,sizeof(*context));
            if(!context) { processor.loading=NO; processor.callback(@"Equalizer audio memory unavailable."); return; }
            context->dsp=processor->_dsp; LiEQRetain(context->dsp);
            MTAudioProcessingTapCallbacks callbacks={kMTAudioProcessingTapCallbacksVersion_0,context,TapInit,TapFinalize,TapPrepare,TapUnprepare,TapProcess};
            MTAudioProcessingTapRef tap=NULL;
            OSStatus status=MTAudioProcessingTapCreate(kCFAllocatorDefault,&callbacks,kMTAudioProcessingTapCreationFlag_PostEffects,&tap);
            if(status || !tap) { LiEQRelease(context->dsp); free(context); processor.loading=NO; processor.callback(@"Equalizer audio tap is unavailable for this asset."); return; }
            AVMutableAudioMixInputParameters *parameters=[AVMutableAudioMixInputParameters audioMixInputParametersWithTrack:tracks[0]];
            parameters.audioTapProcessor=tap; CFRelease(tap);
            AVMutableAudioMix *mix=[AVMutableAudioMix audioMix]; mix.inputParameters=@[parameters]; current.audioMix=mix;
            __weak LiAudioEqualizer *weak=processor;
            processor.watchdog=[NSTimer timerWithTimeInterval:0.5 repeats:YES block:^(NSTimer *timer){
                LiAudioEqualizer *p=weak; AVPlayerItem *held=p.item;
                if(!p || !held) { [timer invalidate]; return; }
                double position=CMTimeGetSeconds(held.currentTime); uint64_t frames=LiEQFrames(p->_dsp);
                if(isfinite(position) && position>=p->_lastPosition && frames==p->_lastFrames)
                    p->_withoutProcessing+=fmin(0.5,position-p->_lastPosition);
                else p->_withoutProcessing=0;
                p->_lastPosition=isfinite(position)?position:0; p->_lastFrames=frames;
                if(!p->_reported && (LiEQStatus(p->_dsp)<0 || p->_withoutProcessing>2)) {
                    p->_reported=YES;
                    if(p.callback) p.callback(@"Equalizer is not processing this format or output route; playing without it.");
                }
            }];
            [[NSRunLoop mainRunLoop] addTimer:processor.watchdog forMode:NSRunLoopCommonModes];
            processor.loading=NO;
            processor.callback(nil);
        });
    }];
}
@end
