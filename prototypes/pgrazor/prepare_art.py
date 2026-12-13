"""Prepare PNG artwork for a local prototype checkout. Requires Pillow."""
from concurrent.futures import ThreadPoolExecutor
from io import BytesIO
from pathlib import Path
from urllib.parse import quote
from urllib.request import urlopen
from PIL import Image

REVISION = "db10df75d6f6f92018d9786af0aecc238fecc4ef"
DIRECTORY = Path(__file__).parent / "art"
ASSETS = {'audino': 'Pokemon - 256x256/pokemon_icon_531_00',
 'trubbish': 'Pokemon - 256x256/pokemon_icon_568_00',
 'pikachu': 'Pokemon - 256x256/pokemon_icon_025_00',
 'location': 'Buddy/tx_buddy_souvenir_tiny_compass',
 'hunting': 'Pokemon - 256x256/pokemon_icon_415_00',
 'routes': 'Items/item_route_cube',
 'rallies': 'Post Cards/Item_PostcardBook_Inventory',
 'defenders': 'Pokemon - 256x256/pokemon_icon_149_00',
 'vgp': 'Menu Icons/sfida_icon',
 'party': 'Parties/ic_party_button',
 'display': 'Menu Icons/ic_settings',
 'accounts': 'Menu Icons/switch_icon',
 'home': 'Menu Icons/ui_pokeball_button',
 'snorlax': 'Pokemon - 256x256/pokemon_icon_143_00',
 'field': 'Catch Card/CatchCard_TypeBG_Grass'}

def prepare(item):
    name, path = item
    url = f"https://raw.githubusercontent.com/PokeMiners/pogo_assets/{REVISION}/{quote('Images/' + path)}.png"
    with urlopen(url, timeout=30) as response:
        image = Image.open(BytesIO(response.read())).convert("RGBA")
    if name != "field":
        image = image.crop(image.getbbox())
    image.thumbnail((800, 800) if name == "field" else (168, 168))
    image.save(DIRECTORY / f"{name}.png")

if __name__ == "__main__":
    DIRECTORY.mkdir(exist_ok=True)
    with ThreadPoolExecutor(max_workers=4) as pool:
        list(pool.map(prepare, ASSETS.items()))
