from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent
BLUE = (47, 91, 255)
DARK = (19, 18, 24)
WHITE = (255, 255, 255)


def clock(draw, box, color=WHITE, width=22):
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
    draw.ellipse(box, outline=color, width=width)
    draw.line([(cx, cy), (cx, y0 + (y1 - y0) * 0.27)], fill=color, width=width)
    draw.line([(cx, cy), (x0 + (x1 - x0) * 0.72, y0 + (y1 - y0) * 0.64)], fill=color, width=width)
    r = width / 2
    draw.ellipse((cx - r, cy - r, cx + r, cy + r), fill=color)


icon = Image.new("RGB", (512, 512), BLUE)
d = ImageDraw.Draw(icon)
clock(d, (105, 105, 407, 407), width=32)
icon.save(OUT / "store-icon.png", optimize=True)

graphic = Image.new("RGB", (1024, 500), DARK)
d = ImageDraw.Draw(graphic)
d.rounded_rectangle((58, 86, 382, 410), radius=75, fill=BLUE)
clock(d, (119, 147, 321, 349), width=22)
font_path = r"C:\Windows\Fonts\segoeuib.ttf"
font = ImageFont.truetype(font_path, 82)
d.text((430, 166), "ShiftLimit", fill=WHITE, font=font)
graphic.save(OUT / "feature-graphic.png", optimize=True)
