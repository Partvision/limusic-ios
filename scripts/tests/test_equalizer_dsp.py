"""Runs the actual portable native DSP with a Linux C compiler; no Apple audio claims."""
import ctypes as c
import math
from pathlib import Path
import subprocess
import tempfile
import unittest
ROOT = Path(__file__).resolve().parents[2]

class DSPTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.tmp=tempfile.TemporaryDirectory()
        path=Path(cls.tmp.name)/'eq.so'
        subprocess.run(['cc','-std=c11','-O2','-Wall','-Wextra','-Werror','-shared','-fPIC',
                        str(ROOT/'iosApp/Limusic/Audio/LiEqualizerDSP.c'),'-lm','-o',str(path)],check=True)
        cls.lib=c.CDLL(str(path))
        for name in ('LiEQCreate',): getattr(cls.lib,name).restype=c.c_void_p
        cls.lib.LiEQConfigure.argtypes=[c.c_void_p,c.POINTER(c.c_double),c.c_double]
        cls.lib.LiEQPrepare.argtypes=[c.c_void_p,c.c_double,c.c_uint]
        cls.lib.LiEQSample.argtypes=[c.c_void_p,c.c_float,c.c_uint]; cls.lib.LiEQSample.restype=c.c_float
        for name in ('LiEQReset','LiEQRelease','LiEQBeginBuffer','LiEQStatus'):
            getattr(cls.lib,name).argtypes=[c.c_void_p]
    @classmethod
    def tearDownClass(cls): cls.tmp.cleanup()
    def setUp(self):
        self.dsp=self.lib.LiEQCreate(); self.assertTrue(self.dsp)
        self.addCleanup(self.lib.LiEQRelease,self.dsp)
    def configure(self,bands=None,preamp=0,rate=48000,channels=1):
        gains=(c.c_double*10)(*(bands or [0]*10))
        self.lib.LiEQConfigure(self.dsp,gains,preamp)
        self.assertEqual(self.lib.LiEQPrepare(self.dsp,rate,channels),1)
    def amplitude(self,freq,rate=48000):
        power=0; count=0
        for sample in range(rate):
            x=0.1*math.sin(2*math.pi*freq*sample/rate)
            y=self.lib.LiEQSample(self.dsp,x,0)
            if sample>rate//2: power+=y*y; count+=1
        return math.sqrt(power/count)
    def test_flat_bypass_and_channel_independence(self):
        self.configure(channels=2)
        for x in (0,0.2,-0.5,0.9):
            self.assertAlmostEqual(self.lib.LiEQSample(self.dsp,x,0),x,places=6)
            self.assertAlmostEqual(self.lib.LiEQSample(self.dsp,0,1),0,places=6)
    def test_all_ten_band_centres_match_gain_at_44_and_48k(self):
        for rate in (44100,48000):
            for band,freq in enumerate((31,62,125,250,500,1000,2000,4000,8000,16000)):
                for gain in (-6,6):
                    gains=[0]*10; gains[band]=gain
                    self.configure(gains,rate=rate)
                    db=20*math.log10(self.amplitude(freq,rate)/(0.1/math.sqrt(2)))
                    self.assertAlmostEqual(db,gain,delta=0.15)
    def test_preamp_headroom_clipping_and_invalid_input(self):
        self.configure(preamp=-6)
        self.assertAlmostEqual(self.lib.LiEQSample(self.dsp,0.2,0),0.2*10**(-6/20),places=6)
        self.assertEqual(self.lib.LiEQSample(self.dsp,float('nan'),0),0)
        self.configure(preamp=20)
        self.assertEqual(self.lib.LiEQSample(self.dsp,0.9,0),1)
    def test_nyquist_and_invalid_format(self):
        gains=[0]*10; gains[-1]=12
        self.configure(gains,rate=22050)
        self.assertAlmostEqual(self.lib.LiEQSample(self.dsp,0.2,0),0.2,places=6)
        self.assertEqual(self.lib.LiEQPrepare(self.dsp,48000,9),0)
        self.assertEqual(self.lib.LiEQStatus(self.dsp),-1)
    def test_setting_change_is_smoothed_and_stereo_coherent(self):
        self.configure(channels=2)
        gains=(c.c_double*10)(*([0]*10))
        self.lib.LiEQConfigure(self.dsp,gains,-6); self.lib.LiEQBeginBuffer(self.dsp)
        first=self.lib.LiEQSample(self.dsp,0.2,0)
        self.assertGreater(first,0.19)
        self.assertAlmostEqual(first,self.lib.LiEQSample(self.dsp,0.2,1),places=6)
        for _ in range(1000):
            a=self.lib.LiEQSample(self.dsp,0.2,0); b=self.lib.LiEQSample(self.dsp,0.2,1)
            self.assertAlmostEqual(a,b,places=6)
        self.assertAlmostEqual(a,0.2*10**(-6/20),places=5)

if __name__=='__main__': unittest.main()
