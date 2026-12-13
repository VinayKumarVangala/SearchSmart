package com.searchsmart.data;

import com.searchsmart.model.Product;
import com.searchsmart.model.SearchTerm;
import com.searchsmart.model.TermType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Deterministic seeded synthetic e-commerce catalog & searchable-term generator
 * modeled after everyday Amazon / Flipkart shopping across 28 A-to-Z categories.
 *
 * Prioritizes:
 * - Rich single-word everyday items, brands, and categories (1,000+ single-word terms)
 * - Short 2-word everyday product names ("hair oil", "skin care", "washing machine", "samsung fridge")
 * - Clean 3-word product models ("Apple MacBook Air", "LG 7kg Washer", "Nike Running Shoes")
 * - Minimal curated multi-word showcase phrases instead of artificial long filler sentences
 *
 * Guarantees >= targetUniqueTerms (default 12,000) unique normalized terms after deduplication.
 * All generated catalogue records are explicitly marked synthetic.
 */
public final class SyntheticCatalogGenerator {

    public record GeneratedDataset(
            List<Product> products,
            List<SearchTerm> dictionary,
            int rawTermsGeneratedBeforeDedupe,
            Map<String, Integer> termCountsByType,
            Map<String, Integer> productCountsByCategory,
            long seed
    ) {
    }

    private record CategorySpec(
            String categoryName,
            String[] brands,
            String[] singleWordItems,
            String[] twoWordItems,
            String[] shortSpecs,
            int minPriceInr,
            int maxPriceInr
    ) {
    }

    private static final List<CategorySpec> CATEGORY_SPECS = List.of(
            new CategorySpec(
                    "Laptops",
                    new String[]{"ASUS", "Dell", "HP", "Lenovo", "Apple", "Acer", "MSI", "Samsung", "LG", "Gigabyte", "Microsoft", "Honor", "Infinix", "Avita", "Fujitsu", "Razer", "Alienware"},
                    new String[]{"laptop", "laptops", "notebook", "ultrabook", "chromebook", "macbook", "surface", "thinkpad", "zenbook", "ideapad", "pavilion", "inspiron", "spectre", "legion", "victus", "predator", "vivobook", "probook", "elitebook", "workstation", "netbook"},
                    new String[]{"gaming laptop", "student laptop", "coding laptop", "business laptop", "touchscreen laptop", "oled laptop", "slim laptop", "creator laptop", "macbook air", "macbook pro", "microsoft surface", "dell xps", "asus rog", "hp omen", "lenovo yoga", "acer swift", "msi stealth"},
                    new String[]{"14", "15", "16", "Air", "Pro", "Ultra", "OLED", "Evo", "M3", "i5", "i7", "Ryzen", "16GB", "32GB", "512GB", "1TB", "RTX", "Slim"},
                    32000, 185000
            ),
            new CategorySpec(
                    "Smartphones",
                    new String[]{"Apple", "Samsung", "OnePlus", "Google", "Xiaomi", "Nothing", "Vivo", "Realme", "Motorola", "iQOO", "Oppo", "Poco", "Redmi", "Tecno", "Lava", "Nokia"},
                    new String[]{"smartphone", "smartphones", "mobile", "mobiles", "phone", "phones", "iphone", "galaxy", "pixel", "nord", "fold", "flip", "handset", "android", "cellphone", "phablet", "keypad", "flagship"},
                    new String[]{"5g phone", "camera phone", "gaming phone", "android phone", "mobile phone", "foldable phone", "budget phone", "dual sim", "iphone 15", "iphone 16", "galaxy s24", "galaxy s25", "pixel 9", "oneplus 13", "redmi note", "poco x6"},
                    new String[]{"5G", "Pro", "Plus", "Ultra", "Max", "Lite", "FE", "Neo", "Turbo", "128GB", "256GB", "512GB", "AMOLED", "120Hz", "Titanium"},
                    9000, 145000
            ),
            new CategorySpec(
                    "Audio",
                    new String[]{"Sony", "Bose", "Apple", "Sennheiser", "JBL", "boAt", "Nothing", "Marshall", "Anker", "Skullcandy", "Soundcore", "Noise", "Boult", "Zebronics", "Ptron", "Harman"},
                    new String[]{"headphones", "headphone", "earbuds", "earbud", "earphones", "earphone", "airpods", "neckband", "speaker", "speakers", "soundbar", "subwoofer", "woofer", "headset", "headsets", "boombox", "walkman", "tws", "anc", "bluetooth"},
                    new String[]{"wireless headphones", "bluetooth speaker", "party speaker", "bluetooth earbuds", "wired earphones", "gaming headset", "studio headphones", "neckband earphones", "portable speaker", "home theater", "dolby soundbar", "noise cancelling", "over ear", "in ear", "sport earbuds", "wh-1000xm5"},
                    new String[]{"Wireless", "ANC", "Bluetooth", "Pro", "Max", "Mini", "Studio", "Bass", "Sport", "Spatial", "HiFi", "Dolby", "Portable", "Waterproof"},
                    799, 38000
            ),
            new CategorySpec(
                    "Home Appliances",
                    new String[]{"LG", "Samsung", "Whirlpool", "Godrej", "Haier", "Bosch", "IFB", "Philips", "Dyson", "Voltas", "Daikin", "BlueStar", "Havells", "Bajaj", "Crompton", "Orient", "Kent", "Aquaguard", "Usha", "Prestige"},
                    new String[]{"fridge", "refrigerator", "freezer", "washer", "dishwasher", "microwave", "oven", "otg", "geyser", "heater", "cooler", "fan", "chimney", "iron", "steamer", "toaster", "kettle", "mixer", "grinder", "juicer", "blender", "vacuum", "purifier", "humidifier", "dehumidifier", "ac", "inverter", "stabilizer", "induction", "dispenser"},
                    new String[]{"washing machine", "air conditioner", "air fryer", "air purifier", "water purifier", "mixer grinder", "vacuum cleaner", "robot vacuum", "microwave oven", "coffee maker", "espresso machine", "water heater", "room heater", "air cooler", "ceiling fan", "table fan", "exhaust fan", "steam iron", "dry iron", "electric kettle", "sandwich maker", "hand blender", "food processor", "rice cooker", "induction cooktop", "double door", "single door", "front load", "top load", "split ac", "window ac"},
                    new String[]{"Inverter", "FrostFree", "5Star", "Digital", "Smart", "HEPA", "7kg", "8kg", "250L", "300L", "1.5Ton", "1500W", "2000W", "Compact", "AutoClean"},
                    1499, 68000
            ),
            new CategorySpec(
                    "Hair Care",
                    new String[]{"L'Oreal", "Dove", "Tresemme", "Kerastase", "Minimalist", "Mamaearth", "BBlunt", "Moroccanoil", "Pantene", "Biotique", "Indulekha", "Parachute", "Sunsilk", "Garnier", "ClinicPlus", "HeadShoulders", "Wow", "Plum", "Pilgrim", "Schwarzkopf"},
                    new String[]{"shampoo", "conditioner", "serum", "oil", "hairfall", "dandruff", "keratin", "biotin", "argan", "comb", "brush", "hairbrush", "dryer", "hairdryer", "straightener", "curler", "trimmer", "gel", "wax", "pomade", "mousse", "spray", "tonic", "henna", "color", "dye", "rollers", "clips", "scrunchie", "headband"},
                    new String[]{"hair oil", "hair serum", "hair mask", "hair cream", "hair gel", "hair wax", "hair spray", "hair dryer", "hair straightener", "hair curler", "hair brush", "hair color", "dry shampoo", "scalp scrub", "scalp tonic", "onion oil", "coconut oil", "castor oil", "almond oil", "argan oil", "keratin shampoo", "biotin shampoo", "anti dandruff", "sulfate free", "frizz control", "heat protectant", "leave in", "hair spa", "wooden comb", "detangler brush"},
                    new String[]{"SulfateFree", "Keratin", "Biotin", "Argan", "Onion", "Herbal", "Smooth", "Repair", "Volume", "Gloss", "200ml", "500ml", "Organic", "Natural"},
                    180, 4200
            ),
            new CategorySpec(
                    "Skin Care",
                    new String[]{"Cetaphil", "Minimalist", "La Roche-Posay", "CeraVe", "Neutrogena", "Plum", "Dot & Key", "The Ordinary", "Bioderma", "Nivea", "Ponds", "Lakme", "Himalaya", "Garnier", "Vaseline", "Olay", "Clinique", "DermaCo", "Aqualogica", "Foxtale"},
                    new String[]{"skincare", "sunscreen", "moisturizer", "moisturiser", "cleanser", "facewash", "toner", "retinol", "niacinamide", "salicylic", "hyaluronic", "ceramide", "lotion", "cream", "scrub", "exfoliant", "micellar", "sheetmask", "balm", "lipbalm", "mist", "essence", "emulsion", "ampoule", "peel", "collagen", "peptides", "aloe", "rosewater", "glycerin"},
                    new String[]{"skin care", "face wash", "face serum", "face cream", "face mask", "face scrub", "face pack", "face oil", "night cream", "day cream", "eye cream", "eye gel", "lip balm", "lip scrub", "sheet mask", "clay mask", "gel cleanser", "foam cleanser", "micellar water", "rose water", "aloe gel", "vitamin c", "sunscreen spf", "matte sunscreen", "body lotion", "body butter", "hand cream", "foot cream", "acne patch", "dark spot"},
                    new String[]{"SPF50", "OilFree", "Matte", "Hydrating", "Gentle", "Retinol", "VitaminC", "Ceramide", "50ml", "100ml", "Sensitive", "Glow", "Repair"},
                    150, 3800
            ),
            new CategorySpec(
                    "Personal Care",
                    new String[]{"Nivea", "Dove", "Gillette", "Philips", "Colgate", "Oral-B", "Sensodyne", "Dettol", "Lifebuoy", "Pears", "Axe", "Fogg", "WildStone", "Bellavita", "ParkAvenue", "Beardo", "BombayShaving", "OldSpice", "Rexona", "Yardley"},
                    new String[]{"perfume", "perfumes", "deodorant", "deo", "cologne", "fragrance", "attar", "soap", "soaps", "bodywash", "showergel", "toothpaste", "toothbrush", "mouthwash", "floss", "razor", "razors", "shaver", "epilator", "aftershave", "talc", "powder", "loofah", "wipes", "sanitizer", "handwash", "tissues", "cotton", "earbuds", "antiperspirant"},
                    new String[]{"body wash", "shower gel", "hand wash", "beard oil", "beard trimmer", "beard wash", "shaving foam", "shaving gel", "shaving cream", "after shave", "electric toothbrush", "body spray", "pocket perfume", "roll on", "bath salt", "bath bomb", "wet wipes", "facial tissue", "cotton pads", "nail cutter", "pumice stone", "body scrub", "body mist", "hair removal", "grooming kit"},
                    new String[]{"Fresh", "Classic", "Sensitive", "Charcoal", "Mint", "Aqua", "Woody", "Citrus", "Floral", "Musk", "Herbal", "Rechargeable", "Waterproof"},
                    99, 5500
            ),
            new CategorySpec(
                    "Wearables",
                    new String[]{"Apple", "Samsung", "Garmin", "Fitbit", "Amazfit", "Noise", "Fire-Boltt", "OnePlus", "Huawei", "Fossil", "boAt", "Realme", "Redmi", "Withings", "Polar", "Ultrahuman"},
                    new String[]{"smartwatch", "smartwatches", "wearable", "wearables", "tracker", "pedometer", "forerunner", "garmin", "fitbit", "amazfit", "iwatch", "strap", "band", "watchband", "smartring"},
                    new String[]{"smart watch", "fitness band", "fitness tracker", "gps watch", "running watch", "smart ring", "calling watch", "amoled watch", "kids smartwatch", "sport watch", "hybrid watch", "watch strap", "silicone strap", "metal strap", "sleep tracker"},
                    new String[]{"AMOLED", "GPS", "LTE", "Titanium", "5ATM", "SpO2", "Ultra", "Pro", "Classic", "44mm", "46mm", "Sport"},
                    1499, 65000
            ),
            new CategorySpec(
                    "Accessories",
                    new String[]{"Logitech", "Keychron", "Anker", "Belkin", "Spigen", "SanDisk", "Samsung", "Razer", "UGREEN", "Portronics", "Kingston", "Crucial", "WD", "Seagate", "TP-Link", "Netgear", "Zebronics", "HP"},
                    new String[]{"mouse", "keyboard", "keyboards", "webcam", "monitor", "monitors", "router", "modem", "ssd", "hdd", "pendrive", "flashdrive", "sdcard", "microsd", "charger", "adapter", "cable", "hub", "dock", "powerbank", "tripod", "mousepad", "deskmat", "stylus", "dongle", "splitter", "ups", "printer", "scanner", "cartridge"},
                    new String[]{"wireless mouse", "gaming mouse", "ergonomic mouse", "mechanical keyboard", "wireless keyboard", "power bank", "fast charger", "gan charger", "usb hub", "portable ssd", "external hdd", "memory card", "pen drive", "laptop stand", "cooling pad", "laptop bag", "laptop sleeve", "phone case", "screen guard", "tempered glass", "hdmi cable", "type c", "wifi router", "mesh router", "laser printer", "inkjet printer", "desk mat", "webcam 4k"},
                    new String[]{"Wireless", "USB-C", "65W", "100W", "20000mAh", "512GB", "1TB", "2TB", "NVMe", "RGB", "4K", "Silent", "Ergonomic", "Braided"},
                    299, 28000
            ),
            new CategorySpec(
                    "Televisions",
                    new String[]{"Sony", "Samsung", "LG", "TCL", "Hisense", "Xiaomi", "Vu", "OnePlus", "Acer", "Toshiba", "Panasonic", "Philips", "Haier", "Kodak", "Blaupunkt", "BenQ"},
                    new String[]{"tv", "tvs", "television", "televisions", "oled", "qled", "miniled", "projector", "projectors", "firestick", "chromecast", "appletv", "remote", "wallmount", "antenna", "screen"},
                    new String[]{"smart tv", "4k tv", "oled tv", "qled tv", "android tv", "google tv", "led tv", "32 inch", "43 inch", "55 inch", "65 inch", "75 inch", "home projector", "mini projector", "streaming stick", "tv stand", "wall mount", "universal remote", "set top"},
                    new String[]{"32inch", "43inch", "50inch", "55inch", "65inch", "4K", "8K", "HDR", "OLED", "QLED", "120Hz", "Dolby"},
                    11999, 195000
            ),
            new CategorySpec(
                    "Cameras",
                    new String[]{"Canon", "Nikon", "Sony", "Fujifilm", "GoPro", "DJI", "Insta360", "Panasonic", "Leica", "Sigma", "Tamron", "Kodak", "Polaroid", "Zhiyun", "Manfrotto", "SanDisk"},
                    new String[]{"camera", "cameras", "dslr", "mirrorless", "camcorder", "gopro", "drone", "drones", "gimbal", "lens", "lenses", "flash", "speedlight", "binocular", "binoculars", "telescope", "polaroid", "instax", "monopod", "softbox", "ringlight", "reflector", "filter", "viewfinder"},
                    new String[]{"action camera", "instant camera", "vlogging camera", "security camera", "cctv camera", "dash camera", "camera lens", "prime lens", "zoom lens", "camera bag", "camera tripod", "phone gimbal", "ring light", "studio light", "memory card", "camera battery", "nd filter", "mini drone"},
                    new String[]{"4K", "FullFrame", "APS-C", "50mm", "24-70mm", "Waterproof", "Stabilized", "Pro", "Mini", "MarkII", "Creator"},
                    2499, 185000
            ),
            new CategorySpec(
                    "Gaming",
                    new String[]{"Sony", "Microsoft", "Nintendo", "Razer", "SteelSeries", "HyperX", "Corsair", "Logitech", "ASUS", "MSI", "Acer", "Alienware", "Elgato", "Secretlab", "GreenSoul", "CosmicByte"},
                    new String[]{"playstation", "ps5", "xbox", "nintendo", "switch", "console", "controller", "gamepad", "joystick", "vr", "oculus", "meta", "steering", "capture", "streamdeck", "esports"},
                    new String[]{"gaming chair", "gaming desk", "gaming monitor", "gaming keyboard", "gaming mouse", "gaming headset", "wireless controller", "ps5 controller", "xbox controller", "vr headset", "capture card", "racing wheel", "flight stick", "mouse bungee", "rgb strip", "steam deck", "handheld console", "gaming glasses"},
                    new String[]{"RGB", "144Hz", "240Hz", "Wireless", "Pro", "Elite", "Haptic", "Mechanical", "Ergonomic", "4K", "LowLatency"},
                    1299, 75000
            ),
            new CategorySpec(
                    "Mens Fashion",
                    new String[]{"Levi's", "Nike", "Adidas", "Puma", "Zara", "H&M", "AllenSolly", "VanHeusen", "PeterEngland", "LouisPhilippe", "USPolo", "JackJones", "TommyHilfiger", "CalvinKlein", "Manyavar", "Fabindia", "Wrangler", "PepeJeans", "Arrow", "Mufti"},
                    new String[]{"shirt", "shirts", "tshirt", "tshirts", "polo", "jeans", "denim", "trousers", "chinos", "pants", "shorts", "joggers", "trackpants", "jacket", "jackets", "hoodie", "hoodies", "sweatshirt", "sweater", "pullover", "blazer", "suit", "kurta", "sherwani", "pyjama", "dhoti", "vest", "briefs", "boxers", "socks", "belt", "wallet", "tie", "cap", "beanie", "gloves", "muffler", "raincoat", "windcheater", "overcoat"},
                    new String[]{"formal shirt", "casual shirt", "cotton shirt", "linen shirt", "denim jacket", "leather jacket", "bomber jacket", "puffer jacket", "polo tshirt", "oversized tshirt", "slim jeans", "cargo pants", "track pants", "chino trousers", "kurta set", "nehru jacket", "leather belt", "leather wallet", "bow tie", "swimming trunks", "thermal wear", "gym vest", "night suit"},
                    new String[]{"Cotton", "Linen", "SlimFit", "Regular", "Oversized", "Denim", "Leather", "Wool", "Fleece", "Black", "Navy", "White", "Classic"},
                    399, 14999
            ),
            new CategorySpec(
                    "Womens Fashion",
                    new String[]{"Zara", "H&M", "Fabindia", "Biba", "W", "Aurelia", "Mango", "Forever21", "Only", "VeroModa", "MarksSpencer", "GlobalDesi", "Soch", "Sabyasachi", "NykaaFashion", "AllenSolly", "Levi's", "Nike", "Puma", "Lavie"},
                    new String[]{"saree", "sarees", "kurti", "kurtis", "dress", "dresses", "gown", "lehenga", "salwar", "anarkali", "dupatta", "stole", "scarf", "shawl", "leggings", "jeggings", "palazzo", "skirt", "skirts", "top", "tops", "blouse", "tunic", "jumpsuit", "romper", "cardigan", "shrug", "poncho", "trench", "handbag", "handbags", "tote", "clutch", "slingbag", "purse", "satchel", "nighty", "kaftan", "lingerie", "activewear"},
                    new String[]{"silk saree", "cotton saree", "cotton kurti", "maxi dress", "midi dress", "party dress", "summer dress", "kurta set", "lehenga choli", "palazzo pants", "wide jeans", "crop top", "denim skirt", "tote bag", "sling bag", "shoulder bag", "evening clutch", "sports bra", "yoga pants", "winter coat", "trench coat", "woolen shawl", "night wear"},
                    new String[]{"Silk", "Cotton", "Georgette", "Chiffon", "Linen", "Embroidered", "Floral", "Printed", "Solid", "Ethnic", "Casual", "Party"},
                    449, 18999
            ),
            new CategorySpec(
                    "Footwear",
                    new String[]{"Nike", "Adidas", "Puma", "Reebok", "Skechers", "NewBalance", "ASICS", "Converse", "Vans", "Crocs", "Bata", "Woodland", "Clarks", "RedTape", "Campus", "Sparx", "Birkenstock", "Metro", "Mochi", "HushPuppies"},
                    new String[]{"shoes", "shoe", "sneakers", "sneaker", "trainers", "sandals", "sandal", "slippers", "slipper", "chappal", "loafers", "loafer", "moccasins", "boots", "boot", "heels", "stilettos", "wedges", "flats", "ballerinas", "clogs", "crocs", "oxfords", "brogues", "derbies", "espadrilles", "mules", "slides", "flipflops", "insoles", "shoelaces"},
                    new String[]{"running shoes", "walking shoes", "sports shoes", "training shoes", "casual shoes", "formal shoes", "leather shoes", "canvas shoes", "white sneakers", "high tops", "chelsea boots", "hiking boots", "trekking shoes", "football studs", "cricket shoes", "badminton shoes", "flip flops", "block heels", "kolhapuri chappal", "bellies flats", "memory foam", "shoe rack", "shoe polish"},
                    new String[]{"Running", "Leather", "Canvas", "Mesh", "Waterproof", "SlipOn", "Air", "Cushioned", "Light", "Classic", "Sport", "Formal"},
                    399, 19999
            ),
            new CategorySpec(
                    "Watches & Jewellery",
                    new String[]{"Titan", "Fastrack", "Casio", "Timex", "Fossil", "Seiko", "Citizen", "Tissot", "DanielWellington", "G-Shock", "Sonata", "Tanishq", "CaratLane", "Giva", "Kalyan", "Malabar", "Ray-Ban", "Oakley", "VincentChase", "Lenskart"},
                    new String[]{"watch", "watches", "chronograph", "gshock", "necklace", "necklaces", "chain", "pendant", "earrings", "earring", "studs", "jhumka", "hoops", "bracelet", "bangle", "bangles", "anklet", "ring", "rings", "mangalsutra", "brooch", "cufflinks", "sunglasses", "eyewear", "spectacles", "goggles", "aviators", "wayfarers", "jewellery", "jewelry"},
                    new String[]{"analog watch", "digital watch", "automatic watch", "leather watch", "metal watch", "gold chain", "silver chain", "silver ring", "diamond ring", "pearl necklace", "gold earrings", "silver bracelet", "charm bracelet", "couple watches", "polarized sunglasses", "bluecut glasses", "reading glasses", "jewellery box", "watch box"},
                    new String[]{"Analog", "Digital", "Automatic", "Chronograph", "Gold", "Silver", "RoseGold", "Sterling", "Polarized", "Minimal", "Classic"},
                    499, 45000
            ),
            new CategorySpec(
                    "Kitchen & Dining",
                    new String[]{"Prestige", "Hawkins", "Milton", "Cello", "Pigeon", "Borosil", "Corelle", "Tupperware", "Butterfly", "Wonderchef", "Meyer", "Vinod", "Bergner", "LaOpala", "Signoraware", "Solimo", "Victorinox", "Pyrex", "Stahl", "ClayCraft"},
                    new String[]{"cooker", "pan", "pans", "tawa", "kadhai", "wok", "saucepan", "skillet", "pot", "casserole", "bottle", "bottles", "flask", "thermos", "tumbler", "sipper", "jug", "pitcher", "mug", "mugs", "cup", "cups", "glass", "glasses", "plate", "plates", "bowl", "bowls", "spoon", "fork", "knife", "knives", "chopper", "grater", "peeler", "strainer", "colander", "spatula", "ladle", "whisk", "rollingpin", "lunchbox", "tiffin", "container", "containers", "jar", "jars", "tray", "kettle", "teapot", "coffeepot", "apron"},
                    new String[]{"pressure cooker", "frying pan", "grill pan", "cast iron", "nonstick pan", "dosa tawa", "roti tawa", "water bottle", "copper bottle", "steel bottle", "insulated flask", "coffee mug", "tea cups", "dinner set", "cutlery set", "knife set", "chopping board", "lunch box", "storage container", "spice box", "masala box", "oil dispenser", "vegetable chopper", "measuring cups", "baking tray", "cake mould", "ice tray", "dish rack", "kitchen towel"},
                    new String[]{"Steel", "NonStick", "CastIron", "Triply", "Glass", "Ceramic", "Copper", "Insulated", "LeakProof", "500ml", "1L", "3L", "5L"},
                    199, 12999
            ),
            new CategorySpec(
                    "Furniture & Decor",
                    new String[]{"IKEA", "Pepperfry", "UrbanLadder", "Wakefit", "Sleepwell", "Kurlon", "Duroflex", "Nilkamal", "GodrejInterio", "GreenSoul", "Featherlite", "Spaces", "BombayDyeing", "Portico", "Solimo", "Wipro", "Syska", "Philips", "Chumbak", "HomeCentre"},
                    new String[]{"sofa", "sofas", "couch", "recliner", "bed", "beds", "mattress", "mattresses", "chair", "chairs", "stool", "ottoman", "table", "tables", "desk", "desks", "wardrobe", "almirah", "cupboard", "cabinet", "bookshelf", "shelf", "rack", "dresser", "nightstand", "bench", "curtain", "curtains", "blinds", "bedsheet", "bedsheets", "blanket", "quilt", "comforter", "duvet", "pillow", "pillows", "cushion", "cushions", "towel", "towels", "rug", "carpet", "doormat", "lamp", "lamps", "chandelier", "clock", "mirror", "vase", "frame", "wallpaper", "candles"},
                    new String[]{"office chair", "study table", "computer desk", "standing desk", "dining table", "coffee table", "side table", "bedside table", "queen bed", "king bed", "foam mattress", "orthopedic mattress", "sofa bed", "bean bag", "shoe cabinet", "tv unit", "wall shelf", "book shelf", "table lamp", "floor lamp", "study lamp", "wall clock", "wall mirror", "photo frame", "cotton bedsheet", "blackout curtain", "bath towel", "memory pillow", "scented candle", "fairy lights"},
                    new String[]{"Wooden", "Teak", "Ergonomic", "Orthopedic", "King", "Queen", "Single", "Cotton", "Velvet", "Foldable", "Modern", "Minimal"},
                    299, 55000
            ),
            new CategorySpec(
                    "Groceries",
                    new String[]{"Amul", "MotherDairy", "Nestle", "CountryDelight", "Nandini", "Aavin", "Tata", "Aashirvaad", "Fortune", "Nescafe", "Bru", "Dabur", "Saffola", "Kelloggs", "Quaker", "Britannia", "Sunfeast", "Maggi", "MTR", "Everest", "MDH", "Haldirams", "Cadbury", "Lindt", "Nutella", "OrganicIndia", "24Mantra", "Daawat", "IndiaGate"},
                    new String[]{"milk", "butter", "cheese", "paneer", "curd", "ghee", "rice", "basmati", "atta", "flour", "besan", "poha", "dal", "lentils", "pulses", "rajma", "chana", "oil", "tea", "coffee", "sugar", "jaggery", "salt", "honey", "oats", "muesli", "cornflakes", "almonds", "cashews", "walnuts", "pistachios", "raisins", "dates", "peanuts", "chia", "flaxseeds", "biscuits", "cookies", "chocolate", "chocolates", "pasta", "noodles", "vermicelli", "ketchup", "sauce", "mayonnaise", "jam", "pickle", "spices", "turmeric", "pepper", "cardamom", "cinnamon"},
                    new String[]{"milk amul", "milk motherdairy", "milk nestle", "milk countrydelight", "milk nandini", "milk aavin", "milk almond", "milk powder", "toned milk", "full cream milk", "basmati rice", "brown rice", "wheat atta", "olive oil", "mustard oil", "sunflower oil", "coconut oil", "desi ghee", "cow ghee", "peanut butter", "almond butter", "green tea", "black tea", "masala chai", "instant coffee", "filter coffee", "roasted coffee", "raw honey", "rolled oats", "dry fruits", "mixed nuts", "dark chocolate", "soy sauce", "tomato ketchup", "garam masala"},
                    new String[]{"Organic", "Pure", "Natural", "Whole", "Toned", "FullCream", "Roasted", "Unsalted", "Classic", "Premium", "500ml", "1L", "500g", "1kg", "2kg"},
                    45, 3200
            ),
            new CategorySpec(
                    "Fitness & Sports",
                    new String[]{"Decathlon", "Nivia", "Yonex", "Cosco", "SG", "SS", "MRF", "Kookaburra", "MuscleBlaze", "OptimumNutrition", "Boldfit", "Strauss", "CultSport", "Hero", "Firefox", "Garmin", "Nike", "Adidas", "Puma", "Lifelong"},
                    new String[]{"dumbbell", "dumbbells", "barbell", "kettlebell", "treadmill", "cycle", "bicycle", "elliptical", "rower", "bench", "pullup", "pushup", "bat", "ball", "racket", "racquet", "shuttlecock", "football", "basketball", "volleyball", "tennis", "cricket", "badminton", "swimming", "goggles", "skateboard", "skates", "protein", "whey", "creatine", "bcaa", "shaker", "gloves", "knee", "wristband", "roller", "mat", "bottle"},
                    new String[]{"yoga mat", "gym bag", "gym gloves", "skipping rope", "jump rope", "resistance band", "pullup bar", "ab roller", "foam roller", "weight bench", "hex dumbbell", "cricket bat", "tennis ball", "leather ball", "badminton racket", "tennis racket", "table tennis", "football boots", "swimming goggles", "mountain bike", "hybrid cycle", "exercise bike", "whey protein", "protein bar", "protein shaker", "sipper bottle", "boxing gloves", "punching bag"},
                    new String[]{"5kg", "10kg", "20kg", "Adjustable", "AntiSlip", "HeavyDuty", "Pro", "Carbon", "Graphite", "Chocolate", "Unflavored", "1kg", "2kg"},
                    199, 48000
            ),
            new CategorySpec(
                    "Books & Stationery",
                    new String[]{"Classmate", "Parker", "Pilot", "Reynolds", "Cello", "Faber-Castell", "Camlin", "Staedtler", "Casio", "Moleskine", "Penguin", "HarperCollins", "Bloomsbury", "OReilly", "Pearson", "McGrawHill", "Arihant", "Doms", "Apsara", "Nataraj"},
                    new String[]{"book", "books", "novel", "novels", "textbook", "biography", "comics", "manga", "encyclopedia", "dictionary", "atlas", "notebook", "notebooks", "diary", "planner", "journal", "register", "pen", "pens", "pencil", "pencils", "marker", "markers", "highlighter", "crayon", "crayons", "sketchpen", "sharpener", "eraser", "ruler", "compass", "stapler", "scissors", "glue", "tape", "folder", "binder", "clipboard", "calculator", "whiteboard", "blackboard", "easel", "canvas", "paintbrush", "watercolor", "acrylic"},
                    new String[]{"fountain pen", "gel pen", "ball pen", "mechanical pencil", "color pencils", "sticky notes", "spiral notebook", "ruled notebook", "daily planner", "desk organizer", "pen stand", "file folder", "scientific calculator", "geometry box", "drawing book", "sketch book", "art kit", "acrylic paint", "oil pastel", "whiteboard marker", "fiction books", "self help", "dsa book", "java book", "coding books", "school bag", "pencil pouch"},
                    new String[]{"A4", "A5", "Ruled", "Unruled", "Pack5", "Pack10", "Hardcover", "Paperback", "FineTip", "Waterproof", "Magnetic", "Scientific"},
                    49, 4500
            ),
            new CategorySpec(
                    "Baby & Kids",
                    new String[]{"Pampers", "MamyPoko", "Huggies", "Johnson's", "Sebamed", "Chicco", "MeeMee", "LuvLap", "PhilipsAvent", "HimalayaBaby", "Mamaearth", "LEGO", "HotWheels", "Barbie", "Funskool", "Fisher-Price", "Nerf", "Hasbro", "Mattel", "Hamleys"},
                    new String[]{"diaper", "diapers", "wipes", "stroller", "pram", "crib", "cradle", "walker", "highchair", "rocker", "bouncer", "bib", "pacifier", "teether", "sterilizer", "toys", "toy", "lego", "blocks", "puzzle", "puzzles", "doll", "dolls", "teddy", "plush", "tricycle", "scooter", "chess", "carrom", "ludo", "monopoly", "uno", "slime", "playdoh", "rattle"},
                    new String[]{"baby diapers", "diaper pants", "baby wipes", "baby oil", "baby lotion", "baby shampoo", "baby soap", "baby powder", "rash cream", "feeding bottle", "sippy cup", "baby carrier", "car seat", "baby blanket", "mosquito net", "play mat", "building blocks", "board game", "card game", "remote car", "rc car", "soft toy", "teddy bear", "action figure", "doll house", "kids bicycle", "kids scooter", "jigsaw puzzle"},
                    new String[]{"Newborn", "Small", "Medium", "Large", "XL", "Soft", "BPAFree", "Organic", "Educational", "Foldable", "Safe", "Washable"},
                    149, 18500
            ),
            new CategorySpec(
                    "Automotive",
                    new String[]{"Studds", "Vega", "Steelbird", "Axor", "RoyalEnfield", "Bosch", "3M", "Michelin", "MRF", "CEAT", "Castrol", "Motul", "Shell", "Philips", "Osram", "70mai", "Qubo", "Portronics", "Bergmann", "Amaron"},
                    new String[]{"helmet", "helmets", "visor", "dashcam", "inflator", "wiper", "wipers", "coolant", "polish", "wax", "shampoo", "microfiber", "cover", "headlight", "foglight", "horn", "jack", "jumper", "mat", "mats", "perfume", "freshener", "sunshade", "bungee", "chainlube", "gloves", "kneeguard", "saddlebag", "tankbag"},
                    new String[]{"full helmet", "half helmet", "riding gloves", "riding jacket", "car charger", "car vacuum", "car cover", "bike cover", "car mats", "seat cover", "car perfume", "air freshener", "phone mount", "mobile holder", "tyre inflator", "air pump", "pressure gauge", "engine oil", "chain lube", "car wash", "car polish", "dashboard cam", "reverse camera", "parking sensor", "jump starter", "led headlight", "wiper blade", "microfiber cloth"},
                    new String[]{"ISI", "DOT", "ECE", "12V", "Digital", "Synthetic", "Waterproof", "Universal", "LED", "HeavyDuty", "MatteBlack", "Pro"},
                    199, 16500
            ),
            new CategorySpec(
                    "Travel & Luggage",
                    new String[]{"Samsonite", "AmericanTourister", "VIP", "Safari", "Skybags", "Wildcraft", "Mokobara", "Assembly", "Tumi", "TommyHilfiger", "Aristocrat", "Delsey", "NasherMiles", "Fastrack", "Gear", "Decathlon"},
                    new String[]{"suitcase", "suitcases", "luggage", "trolley", "backpack", "backpacks", "rucksack", "duffel", "weekender", "briefcase", "messenger", "fannypack", "waistbag", "umbrella", "umbrellas", "poncho", "padlock", "tag", "organizer", "pouch", "toiletry", "adapter"},
                    new String[]{"trolley bag", "cabin bag", "check in", "hard luggage", "soft luggage", "travel backpack", "hiking backpack", "laptop backpack", "duffel bag", "gym duffel", "travel pillow", "neck pillow", "eye mask", "packing cubes", "toiletry bag", "passport holder", "luggage tag", "tsa lock", "travel adapter", "folding umbrella", "rain jacket", "luggage scale"},
                    new String[]{"Cabin", "Medium", "Large", "HardShell", "Polycarbonate", "Waterproof", "TSA", "360Wheel", "Expandable", "30L", "45L", "65L"},
                    299, 24000
            ),
            new CategorySpec(
                    "Pet Supplies",
                    new String[]{"Pedigree", "RoyalCanin", "Drools", "Whiskas", "Me-O", "Sheba", "Farmina", "Purepet", "HimalayaPet", "HUFT", "Trixie", "Kong", "Petsafe", "Wahl", "Catit", "SmartHeart"},
                    new String[]{"dogfood", "catfood", "kibble", "treats", "biscuits", "leash", "collar", "harness", "muzzle", "bowl", "feeder", "litter", "scoop", "scratcher", "kennel", "crate", "carrier", "aquarium", "fishfood", "birdcage", "chew"},
                    new String[]{"dog food", "cat food", "puppy food", "kitten food", "dog treats", "cat treats", "dog leash", "dog collar", "dog harness", "dog bed", "cat bed", "cat litter", "litter box", "pet shampoo", "tick spray", "pet brush", "nail clipper", "dog bowl", "water fountain", "chew toy", "squeaky toy", "cat tree", "pet carrier", "fish food", "aquarium filter"},
                    new String[]{"Puppy", "Adult", "Chicken", "Salmon", "GrainFree", "Small", "Medium", "Large", "1kg", "3kg", "10kg", "Organic"},
                    149, 8500
            ),
            new CategorySpec(
                    "Health & Wellness",
                    new String[]{"Omron", "DrTrust", "Accu-Chek", "DrMorepen", "Beurer", "HealthKart", "HKVitals", "Himalaya", "Dabur", "Zandu", "Patanjali", "Centrum", "CarbamideForte", "TrueBasics", "Fast&Up", "3M", "Dettol", "Hansaplast", "Baidyanath", "Kapiva"},
                    new String[]{"thermometer", "oximeter", "glucometer", "nebulizer", "vaporizer", "steamer", "stethoscope", "massager", "heatingpad", "icepack", "bandage", "bandages", "gauze", "antiseptic", "ointment", "inhaler", "vitamins", "multivitamin", "omega", "calcium", "magnesium", "zinc", "biotin", "ashwagandha", "shilajit", "chyawanprash", "probiotics", "electrolytes", "collagen", "melatonin", "mask", "n95", "gloves", "crutches", "wheelchair"},
                    new String[]{"bp monitor", "blood pressure", "pulse oximeter", "digital thermometer", "infrared thermometer", "sugar machine", "test strips", "weighing scale", "smart scale", "body massager", "neck massager", "foot massager", "heating pad", "hot water", "first aid", "knee cap", "back support", "posture corrector", "wrist brace", "fish oil", "vitamin d3", "vitamin b12", "apple cider", "green coffee", "n95 mask", "hand sanitizer"},
                    new String[]{"Digital", "Automatic", "ClinicallyTested", "Bluetooth", "Rechargeable", "60Caps", "90Tabs", "SugarFree", "Herbal", "Ayurvedic"},
                    99, 14500
            ),
            new CategorySpec(
                    "Tools & Hardware",
                    new String[]{"Bosch", "Stanley", "Black+Decker", "DeWalt", "Makita", "Taparia", "Godrej", "Yale", "Philips", "Syska", "Wipro", "Havells", "Anchor", "GM", "Eveready", "Duracell", "Fevicol", "3M", "Pidilite", "AsianPaints"},
                    new String[]{"drill", "screwdriver", "wrench", "spanner", "hammer", "pliers", "cutter", "saw", "chisel", "level", "clamp", "soldering", "multimeter", "tester", "padlock", "lock", "latch", "hinge", "screws", "nails", "bolts", "tape", "sealant", "adhesive", "superglue", "bulb", "bulbs", "tubelight", "batten", "torch", "flashlight", "lantern", "extension", "socket", "switch", "plug", "battery", "batteries", "ladder", "toolbox"},
                    new String[]{"power drill", "cordless drill", "screwdriver set", "tool kit", "wrench set", "allen key", "measuring tape", "laser measure", "glue gun", "heat gun", "soldering iron", "wire stripper", "angle grinder", "smart lock", "door lock", "led bulb", "smart bulb", "tube light", "emergency light", "extension board", "surge protector", "spike guard", "aa batteries", "aaa batteries", "step ladder", "duct tape", "double tape", "wall putty"},
                    new String[]{"Cordless", "HeavyDuty", "12V", "18V", "9W", "12W", "20W", "Smart", "WiFi", "Rechargeable", "Stainless", "Magnetic", "Set"},
                    99, 18999
            ),
            new CategorySpec(
                    "Musical Instruments",
                    new String[]{"Yamaha", "Fender", "Casio", "Roland", "Ibanez", "Cort", "Juarez", "Kadence", "Vault", "Gibson", "Korg", "Shure", "AudioTechnica", "Focusrite", "Behringer", "D'Addario"},
                    new String[]{"guitar", "guitars", "ukulele", "violin", "cello", "flute", "bansuri", "harmonica", "harmonium", "tabla", "dholak", "cajon", "drums", "drumkit", "piano", "synthesizer", "midi", "trumpet", "saxophone", "kalimba", "sitar", "veena", "mandolin", "microphone", "mic", "amplifier", "amp", "mixer", "capo", "tuner", "metronome", "picks", "strings", "stand"},
                    new String[]{"acoustic guitar", "electric guitar", "bass guitar", "classical guitar", "guitar strings", "guitar bag", "guitar stand", "guitar strap", "guitar amp", "digital piano", "midi keyboard", "music keyboard", "electronic drums", "condenser mic", "dynamic mic", "audio interface", "studio monitor", "mic stand", "pop filter", "boom arm", "clip tuner", "sheet stand", "bamboo flute"},
                    new String[]{"Acoustic", "Electric", "SemiAcoustic", "41inch", "38inch", "61Key", "88Key", "USB", "XLR", "Studio", "Beginner", "Pro"},
                    249, 65000
            )
    );

    private static final String[] CURATED_SHOWCASE_PHRASES = {
            "wireless headphones",
            "wireless headphones noise cancelling",
            "wireless headphones for travel",
            "wireless mouse ergonomic",
            "wireless earbuds bluetooth 5.3",
            "best laptop under 80k",
            "best laptop under 85k",
            "best laptop under 60k",
            "best laptop for coding",
            "best laptop for students",
            "gaming laptop rtx 4060",
            "hair serum frizz control",
            "hair fall control shampoo",
            "skin care sunscreen spf 50",
            "vitamin c face serum",
            "smartphone 5g camera",
            "air fryer digital kitchen",
            "smartwatch built-in gps",
            "mechanical keyboard wireless",
            "portable ssd 1tb usb-c",
            "sony wh-1000xm5",
            "apple macbook",
            "double door fridge",
            "front load washing machine",
            "split air conditioner",
            "microsoft surface laptop",
            "microsoft surface pro",
            "microsoft xbox controller",
            "microsoft wireless mouse",
            "microsoft ergonomic keyboard",
            "samsung galaxy s25",
            "samsung double door fridge",
            "samsung front load washer",
            "samsung 4k smart tv",
            "milk amul full cream",
            "milk motherdairy toned",
            "milk nestle slim",
            "milk countrydelight organic",
            "milk nandini pure"
    };

    private SyntheticCatalogGenerator() {
    }

    public static GeneratedDataset generate(long seed, int targetUniqueTerms) {
        if (targetUniqueTerms < 100) {
            throw new IllegalArgumentException("targetUniqueTerms must be at least 100");
        }
        Random random = new Random(seed);
        List<Product> products = new ArrayList<>();
        Map<String, SearchTerm> uniqueTermsByNormalized = new LinkedHashMap<>();
        Map<String, Integer> productCountsByCategory = new LinkedHashMap<>();
        int[] rawTermCounter = new int[]{0};
        int[] nextTermId = new int[]{1};
        int nextProductId = 1;

        // 1. Create canonical products across all 28 categories (~1,900+ realistic products)
        //    and index ALL categories, brands, single-word everyday items, and 2-word item names first!
        Map<String, List<Product>> productsByCat = new LinkedHashMap<>();
        for (CategorySpec spec : CATEGORY_SPECS) {
            List<Product> catProducts = new ArrayList<>();
            int priceSpan = Math.max(100, spec.maxPriceInr - spec.minPriceInr);

            // Generate 1 representative product per (brand, core item) slice
            int itemsPerBrand = Math.min(4, spec.singleWordItems.length);
            for (int bIdx = 0; bIdx < spec.brands.length; bIdx++) {
                String brand = spec.brands[bIdx];
                for (int k = 0; k < itemsPerBrand; k++) {
                    String item = spec.singleWordItems[(bIdx * 2 + k) % spec.singleWordItems.length];
                    String specTag = spec.shortSpecs[(bIdx * 3 + k) % spec.shortSpecs.length];
                    int price = spec.minPriceInr + (random.nextInt(priceSpan / 100 + 1) * 100);
                    String prodName = brand + " " + capitalizeWords(item) + " " + specTag;

                    Product product = new Product(nextProductId++, prodName, brand, spec.categoryName, price, true);
                    products.add(product);
                    catProducts.add(product);
                }
            }

            // Ensure iconic showcase products exist cleanly for tests & demos
            if ("Audio".equals(spec.categoryName)) {
                Product xm5 = new Product(nextProductId++, "Sony WH-1000XM5 Wireless Headphones", "Sony", "Audio", 29900, true);
                products.add(xm5);
                catProducts.add(0, xm5);
            } else if ("Laptops".equals(spec.categoryName)) {
                Product mb = new Product(nextProductId++, "Apple MacBook Air M3", "Apple", "Laptops", 114900, true);
                Product zb = new Product(nextProductId++, "ASUS ZenBook 14 OLED", "ASUS", "Laptops", 84900, true);
                products.add(mb);
                products.add(zb);
                catProducts.add(0, zb);
                catProducts.add(1, mb);
            }

            productsByCat.put(spec.categoryName, catProducts);
            productCountsByCategory.put(spec.categoryName, catProducts.size());

            // 1a. Category name (1-2 words)
            int firstCatPid = catProducts.get(0).id();
            addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.categoryName, firstCatPid, TermType.CATEGORY);

            // 1b. Every brand (mostly single-word!)
            for (int bIdx = 0; bIdx < spec.brands.length; bIdx++) {
                int pid = catProducts.get((bIdx * itemsPerBrand) % catProducts.size()).id();
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.brands[bIdx], pid, TermType.BRAND);
            }

            // 1c. Every single-word everyday item (fridge, shampoo, conditioner, shoes, guitar, etc.)
            for (int i = 0; i < spec.singleWordItems.length; i++) {
                int pid = catProducts.get(i % catProducts.size()).id();
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.singleWordItems[i], pid, TermType.PRODUCT);
            }

            // 1d. Every crisp 2-word everyday item (hair oil, skin care, washing machine, running shoes, etc.)
            for (int i = 0; i < spec.twoWordItems.length; i++) {
                int pid = catProducts.get(i % catProducts.size()).id();
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.twoWordItems[i], pid, TermType.ALIAS);
            }

            // 1e. Every canonical product name (clean 3-word model)
            for (Product p : catProducts) {
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, p.name(), p.id(), TermType.PRODUCT);
            }
        }

        // 2. Add curated showcase phrases mapped to distinct relevant products in their true categories
        for (int idx = 0; idx < CURATED_SHOWCASE_PHRASES.length; idx++) {
            String phrase = CURATED_SHOWCASE_PHRASES[idx];
            int matchedPid = findBestProductIdForPhrase(productsByCat, products, phrase, idx);
            addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, phrase, matchedPid, TermType.PHRASE);
        }

        // 3a. Item-first multi-brand variants across ALL 28 categories (e.g., "milk Amul", "milk MotherDairy",
        //     "milk Nestle", "fridge LG", "fridge Samsung", "conditioner Dove", "shoes Nike") so searching ANY
        //     common product word returns multiple relevant multi-brand recommendations!
        int maxItemBrandSlots = 0;
        for (CategorySpec spec : CATEGORY_SPECS) {
            int brandsPerItem = Math.min(8, spec.brands.length);
            maxItemBrandSlots = Math.max(maxItemBrandSlots, spec.singleWordItems.length * brandsPerItem);
        }
        for (int slot = 0; slot < maxItemBrandSlots && uniqueTermsByNormalized.size() < targetUniqueTerms; slot++) {
            for (CategorySpec spec : CATEGORY_SPECS) {
                if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                    break;
                }
                int brandsPerItem = Math.min(8, spec.brands.length);
                int totalSlots = spec.singleWordItems.length * brandsPerItem;
                if (slot >= totalSlots) {
                    continue;
                }
                int itemIdx = slot % spec.singleWordItems.length;
                int brandIdx = (slot / spec.singleWordItems.length) % brandsPerItem;
                String item = spec.singleWordItems[itemIdx];
                String brand = spec.brands[(brandIdx + itemIdx) % spec.brands.length];
                List<Product> catProducts = productsByCat.get(spec.categoryName);
                int pid = findBrandProduct(catProducts, brand, slot);
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, item + " " + brand, pid, TermType.PRODUCT);
            }
        }

        // 3b. Round-robin crisp 2-word "Brand + Item" across ALL 28 categories so every category is evenly populated
        int maxBrandItemSlots = 0;
        for (CategorySpec spec : CATEGORY_SPECS) {
            maxBrandItemSlots = Math.max(maxBrandItemSlots, spec.brands.length * spec.singleWordItems.length);
        }
        for (int slot = 0; slot < maxBrandItemSlots && uniqueTermsByNormalized.size() < targetUniqueTerms; slot++) {
            for (CategorySpec spec : CATEGORY_SPECS) {
                if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                    break;
                }
                int totalSlots = spec.brands.length * spec.singleWordItems.length;
                if (slot >= totalSlots) {
                    continue;
                }
                String brand = spec.brands[slot % spec.brands.length];
                String item = spec.singleWordItems[(slot / spec.brands.length) % spec.singleWordItems.length];
                List<Product> catProducts = productsByCat.get(spec.categoryName);
                int pid = findBrandProduct(catProducts, brand, slot);
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + item, pid, TermType.PRODUCT);
            }
        }

        // 4. Round-robin crisp 2-3 word "Brand + TwoWordItem" across ALL 28 categories
        int maxTwoWordSlots = 0;
        for (CategorySpec spec : CATEGORY_SPECS) {
            maxTwoWordSlots = Math.max(maxTwoWordSlots, spec.brands.length * spec.twoWordItems.length);
        }
        for (int slot = 0; slot < maxTwoWordSlots && uniqueTermsByNormalized.size() < targetUniqueTerms; slot++) {
            for (CategorySpec spec : CATEGORY_SPECS) {
                if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                    break;
                }
                int totalSlots = spec.brands.length * spec.twoWordItems.length;
                if (slot >= totalSlots) {
                    continue;
                }
                String brand = spec.brands[slot % spec.brands.length];
                String twoWord = spec.twoWordItems[(slot / spec.brands.length) % spec.twoWordItems.length];
                List<Product> catProducts = productsByCat.get(spec.categoryName);
                int pid = findBrandProduct(catProducts, brand, slot);
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + twoWord, pid, TermType.PRODUCT);
            }
        }

        // 5. Index crisp 2-word "Spec + Item" (e.g., "wireless headphones", "cotton shirt", "organic honey", "cordless drill")
        for (CategorySpec spec : CATEGORY_SPECS) {
            if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                break;
            }
            List<Product> catProducts = productsByCat.get(spec.categoryName);
            int pIdx = 0;
            for (String shortSpec : spec.shortSpecs) {
                for (String item : spec.singleWordItems) {
                    if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                        break;
                    }
                    int pid = catProducts.get(pIdx++ % catProducts.size()).id();
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, shortSpec + " " + item, pid, TermType.PRODUCT);
                }
            }
        }

        // 6. If large benchmark scale requested (25k, 50k, 100k), expand cleanly with compact "Brand + Item + Spec" models
        int round = 0;
        while (uniqueTermsByNormalized.size() < targetUniqueTerms) {
            int before = uniqueTermsByNormalized.size();
            for (CategorySpec spec : CATEGORY_SPECS) {
                List<Product> catProducts = productsByCat.get(spec.categoryName);
                int pIdx = 0;
                for (String brand : spec.brands) {
                    for (int i = 0; i < spec.singleWordItems.length && uniqueTermsByNormalized.size() < targetUniqueTerms; i++) {
                        String item = spec.singleWordItems[i];
                        String shortSpec = spec.shortSpecs[(i + round) % spec.shortSpecs.length];
                        int pid = findBrandProduct(catProducts, brand, pIdx++);
                        String candidate = round == 0
                                ? brand + " " + item + " " + shortSpec
                                : (round == 1
                                        ? brand + " " + shortSpec + " " + item
                                        : brand + " " + item + " " + shortSpec + " v" + round);
                        addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, candidate, pid, TermType.PRODUCT);
                    }
                }
            }
            round++;
            if (uniqueTermsByNormalized.size() == before) {
                Product p = products.get(random.nextInt(products.size()));
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, p.name() + " m" + random.nextInt(1_000_000), p.id(), TermType.PRODUCT);
            }
        }

        // Sort dictionary canonically by normalizedText ascending for deterministic linear scan order
        List<SearchTerm> sortedDictionary = new ArrayList<>(uniqueTermsByNormalized.values());
        sortedDictionary.sort(Comparator.comparing(SearchTerm::normalizedText).thenComparingInt(SearchTerm::id));

        List<SearchTerm> canonicalDictionary = new ArrayList<>(sortedDictionary.size());
        Map<TermType, Integer> typeCounts = new EnumMap<>(TermType.class);
        for (TermType t : TermType.values()) {
            typeCounts.put(t, 0);
        }
        int idSeq = 1;
        for (SearchTerm st : sortedDictionary) {
            SearchTerm canonical = new SearchTerm(idSeq++, st.text(), st.normalizedText(), st.productId(), st.type());
            canonicalDictionary.add(canonical);
            typeCounts.merge(canonical.type(), 1, Integer::sum);
        }

        Map<String, Integer> termCountsByType = new LinkedHashMap<>();
        typeCounts.forEach((k, v) -> termCountsByType.put(k.name(), v));

        return new GeneratedDataset(
                List.copyOf(products),
                List.copyOf(canonicalDictionary),
                rawTermCounter[0],
                Map.copyOf(termCountsByType),
                Map.copyOf(productCountsByCategory),
                seed
        );
    }

    private static int findBrandProduct(List<Product> catProducts, String brand, int fallbackIdx) {
        for (int i = 0; i < catProducts.size(); i++) {
            Product p = catProducts.get((fallbackIdx + i) % catProducts.size());
            if (p.brand().equalsIgnoreCase(brand)) {
                return p.id();
            }
        }
        return catProducts.get(fallbackIdx % catProducts.size()).id();
    }

    private static void addTerm(
            Map<String, SearchTerm> uniqueTermsByNormalized,
            int[] rawTermCounter,
            int[] nextTermId,
            String rawText,
            int productId,
            TermType type
    ) {
        rawTermCounter[0]++;
        String normalized = TextNormalizer.normalize(rawText);
        if (normalized.isEmpty()) {
            return;
        }
        uniqueTermsByNormalized.computeIfAbsent(
                normalized,
                norm -> new SearchTerm(nextTermId[0]++, rawText.trim(), norm, productId, type)
        );
    }

    private static int findBestProductIdForPhrase(
            Map<String, List<Product>> productsByCat,
            List<Product> allProducts,
            String phrase,
            int slotIndex
    ) {
        String norm = TextNormalizer.normalize(phrase);
        String targetCategory = null;
        if (norm.contains("headphone") || norm.contains("earbud") || norm.contains("wh-1000xm5")) targetCategory = "Audio";
        else if (norm.contains("xbox")) targetCategory = "Gaming";
        else if (norm.contains("laptop") || norm.contains("macbook") || norm.contains("surface")) targetCategory = "Laptops";
        else if (norm.contains("milk")) targetCategory = "Groceries";
        else if (norm.contains("tv")) targetCategory = "Televisions";
        else if (norm.contains("smartphone") || norm.contains("phone") || norm.contains("galaxy")) targetCategory = "Smartphones";
        else if (norm.contains("hair") || norm.contains("shampoo") || norm.contains("conditioner")) targetCategory = "Hair Care";
        else if (norm.contains("skin") || norm.contains("sunscreen") || norm.contains("vitamin c")) targetCategory = "Skin Care";
        else if (norm.contains("air fryer") || norm.contains("fridge") || norm.contains("washing") || norm.contains("washer") || norm.contains("air conditioner")) targetCategory = "Home Appliances";
        else if (norm.contains("smartwatch") || norm.contains("watch")) targetCategory = "Wearables";
        else if (norm.contains("mouse") || norm.contains("keyboard") || norm.contains("ssd")) targetCategory = "Accessories";

        if (targetCategory != null) {
            List<Product> list = productsByCat.get(targetCategory);
            if (list != null && !list.isEmpty()) {
                return list.get(slotIndex % list.size()).id();
            }
        }
        return allProducts.get(slotIndex % allProducts.size()).id();
    }

    private static String capitalizeWords(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String[] parts = input.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(' ');
            String p = parts[i];
            if (!p.isEmpty()) {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
            }
        }
        return sb.toString();
    }
}
