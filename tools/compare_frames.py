"""Read the unmodified game screenshots and measure channel differences."""
from pathlib import Path
import argparse
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[1]


def pixels(path):
    with Image.open(path) as image:
        assert image.size == (1920,1080), path
        return np.asarray(image,dtype=np.int16)[:,:,:3]


def compare(folder, player, lens, flag=False):
    a,b = (pixels(folder/(name+'.png')) for name in (player,lens))
    difference = abs(a-b)
    close = (difference.max(axis=2)<=6).mean()
    print(f'{player} / {lens}  RGB {difference.mean():.3f}  within 6 levels {close:.2%}')
    if flag:
        def reds(img):
            r,g,b = img[:420].transpose(2,0,1)
            return np.count_nonzero((r>75) & (r>g*1.8) & (r>b*1.6))
        print(f'Flag mask  {reds(a)} / {reds(b)}')
        if reds(a)<1000 or reds(a)!=reds(b) or close<.975:
            raise SystemExit('Check the remote terrain and flag')


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--wireless', type=Path, default=ROOT/'run/wildQa/screenshots')
    parser.add_argument('--wired', type=Path, default=ROOT/'run/cameraQa/screenshots')
    args=parser.parse_args()
    compare(args.wireless,'01-player','04-lens',True)
    for i,scene in enumerate(('day','night','rain'),1):
        compare(args.wired,f'0{i}-{scene}-player',f'2{i}-{scene}-lens')
