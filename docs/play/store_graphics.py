import cairocffi as cairo, sys, os
from PIL import Image, ImageDraw, ImageFont
FONT = sys.argv[1]; OUT = sys.argv[2]; BANNER = sys.argv[3]
BOLD = os.path.join(FONT, 'lexend_bold.ttf'); REG = os.path.join(FONT, 'lexend_regular.ttf')
TILES = [(0x3B/255, 0x82/255, 0xF6/255), (0x14/255, 0xB8/255, 0xA6/255), (0xF5/255, 0x9E/255, 0x0B/255)]

def rr(ctx, x, y, w, h, r):
    ctx.new_sub_path(); ctx.arc(x+w-r, y+r, r, -1.5708, 0); ctx.arc(x+w-r, y+h-r, r, 0, 1.5708)
    ctx.arc(x+r, y+h-r, r, 1.5708, 3.1416); ctx.arc(x+r, y+r, r, 3.1416, 4.7124); ctx.close_path()

def background(w, h):
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h); ctx = cairo.Context(s)
    g = cairo.RadialGradient(w*0.82, h*0.08, 0, w*0.82, h*0.08, max(w, h)*1.05)
    g.add_color_stop_rgb(0, 0x25/255, 0x63/255, 0xEB/255); g.add_color_stop_rgb(0.45, 0x1E/255, 0x1B/255, 0x4B/255); g.add_color_stop_rgb(1, 0x09/255, 0x09/255, 0x0B/255)
    ctx.set_source(g); ctx.paint(); return s, ctx

def tiles(ctx, x, y, tw, th, gap, r, focus=None):
    for i, c in enumerate(TILES):
        tx = x + i*(tw+gap)
        if focus == i:
            ctx.set_source_rgb(1, 1, 1); rr(ctx, tx-th*0.06, y-th*0.06, tw+th*0.12, th+th*0.12, r*1.3); ctx.fill()
        ctx.set_source_rgb(*c); rr(ctx, tx, y, tw, th, r); ctx.fill()

def to_pil(s):
    w, h = s.get_width(), s.get_height()
    return Image.frombuffer('RGBA', (w, h), bytes(s.get_data()), 'raw', 'BGRA', 0, 1).copy()

def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True); img.convert('RGB').save(path)
    print(path, img.size)

# TV banner 1280×720 (Play) et bannière du lanceur 640×360 (xhdpi = 320×180 dp)
for w, h, path in [(1280, 720, os.path.join(OUT, 'tvBanner.png')), (640, 360, BANNER)]:
    s, ctx = background(w, h); k = w/1280
    tiles(ctx, w - 46*k - 3*200*k - 2*22*k, h - 46*k - 120*k, 200*k, 120*k, 22*k, 18*k, focus=0)
    img = to_pil(s); d = ImageDraw.Draw(img)
    d.text((70*k, 170*k), 'Lumen TV', font=ImageFont.truetype(BOLD, int(150*k)), fill='white')
    save(img, path)

# Image de présentation 1024×500
s, ctx = background(1024, 500)
ctx.set_source_rgba(0.035, 0.035, 0.043, 0.78); rr(ctx, 600, 80, 380, 300, 22); ctx.fill()
tiles(ctx, 624, 190, 104, 66, 14, 12, focus=0)
ctx.set_source_rgba(0.094, 0.094, 0.106, 1); rr(ctx, 624, 284, 164, 70, 12); ctx.fill(); rr(ctx, 800, 284, 156, 70, 12); ctx.fill()
# nuage dessiné (pas de glyphe de police)
ctx.set_source_rgb(0.83, 0.83, 0.85)
for cx, cy, r in [(712, 322, 9), (724, 314, 12), (738, 322, 9)]:
    ctx.arc(cx, cy, r, 0, 6.2832); ctx.fill()
rr(ctx, 703, 320, 44, 11, 5); ctx.fill()
img = to_pil(s); d = ImageDraw.Draw(img)
d.text((56, 150), 'Lumen TV', font=ImageFont.truetype(BOLD, 92), fill='white')
d.text((624, 100), '21:14', font=ImageFont.truetype(BOLD, 58), fill='white')
for x, t in [(642, 'HDMI 1'), (760, 'HDMI 2'), (878, 'HDMI 3')]:
    d.text((x, 232), t, font=ImageFont.truetype(BOLD, 17), fill='white')
d.text((642, 300), '7°', font=ImageFont.truetype(REG, 26), fill=(212, 212, 216))
d.text((818, 300), '12:40', font=ImageFont.truetype(REG, 26), fill=(212, 212, 216))
save(img, os.path.join(OUT, 'featureGraphic.png'))

# Icône Play 512×512 (mêmes tuiles que l'icône de l'app)
s = cairo.ImageSurface(cairo.FORMAT_ARGB32, 512, 512); ctx = cairo.Context(s)
g = cairo.LinearGradient(0, 0, 512, 512); g.add_color_stop_rgb(0, 0x1E/255, 0x1B/255, 0x4B/255); g.add_color_stop_rgb(1, 0x09/255, 0x09/255, 0x0B/255)
ctx.set_source(g); ctx.paint()
tiles(ctx, 76, 150, 104, 212, 14, 20)
save(to_pil(s), os.path.join(OUT, 'icon.png'))
