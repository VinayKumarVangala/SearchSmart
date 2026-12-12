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
 * Deterministic seeded synthetic catalogue and searchable-term generator.
 * Guarantees at least the requested target unique normalized searchable terms
 * (default >= 12,000, satisfying the >= 10,000 unique term requirement) across
 * realistic e-commerce categories: Laptops, Smartphones, Audio, Hair Care,
 * Skin Care, Home Appliances, Wearables, and Accessories.
 *
 * All generated catalogue items and phrases are explicitly flagged synthetic.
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
            String singularLabel,
            String[] brands,
            String[] series,
            String[] qualifiers,
            String[] variants,
            String[] useCases,
            String[] aliases,
            int minPriceInr,
            int maxPriceInr
    ) {
    }

    private static final List<CategorySpec> CATEGORY_SPECS = List.of(
            new CategorySpec(
                    "Laptops", "laptop",
                    new String[]{"ASUS", "Dell", "HP", "Lenovo", "Apple", "Acer", "MSI", "Samsung", "LG", "Gigabyte"},
                    new String[]{"ZenBook", "XPS", "Spectre", "ThinkPad", "MacBook", "Swift", "Stealth", "Galaxy Book", "Gram", "Aero", "ROG Strix", "Legion", "Pavilion", "IdeaPad", "Inspiron"},
                    new String[]{"14", "15", "16", "Air", "Pro", "Ultra", "OLED", "Evo", "Creator", "Gaming", "Business", "Slim"},
                    new String[]{"16GB RAM", "32GB RAM", "512GB SSD", "1TB SSD", "RTX 4060", "RTX 4070", "Intel Core i5", "Intel Core i7", "Ryzen 7", "M3 Chip", "Touchscreen", "120Hz"},
                    new String[]{"for coding", "for students", "for video editing", "for gaming", "for office work", "lightweight", "long battery", "under 50k", "under 80k", "under 100k"},
                    new String[]{"notebook", "ultrabook", "gaming laptop", "workstation laptop", "coding laptop", "student laptop"},
                    38000, 185000
            ),
            new CategorySpec(
                    "Smartphones", "smartphone",
                    new String[]{"Apple", "Samsung", "OnePlus", "Google", "Xiaomi", "Nothing", "Vivo", "Realme", "Motorola", "iQOO"},
                    new String[]{"iPhone 15", "iPhone 16", "Galaxy S24", "Galaxy S25", "OnePlus 13", "Pixel 9", "Xiaomi 14", "Phone 2a", "Vivo X100", "GT 6", "Edge 50", "Neo 9"},
                    new String[]{"Pro", "Plus", "Ultra", "Lite", "FE", "5G", "Max", "Studio", "SE", "Turbo"},
                    new String[]{"128GB", "256GB", "512GB", "AMOLED", "120Hz", "Fast Charging", "Dual SIM", "OIS Camera", "Snapdragon", "Titanium"},
                    new String[]{"for photography", "for gaming", "compact", "5g phone", "best camera", "long battery", "under 20k", "under 30k", "under 50k", "under 80k"},
                    new String[]{"mobile phone", "5g smartphone", "android phone", "camera phone", "gaming phone", "flagship phone"},
                    14000, 145000
            ),
            new CategorySpec(
                    "Audio", "headphones",
                    new String[]{"Sony", "Bose", "Apple", "Sennheiser", "JBL", "boAt", "Nothing", "Marshall", "Anker", "Skullcandy"},
                    new String[]{"WH-1000XM5", "QuietComfort", "AirPods", "Momentum 4", "Tune 770", "Nirvana", "Ear 2", "Major IV", "Soundcore Q45", "Crusher", "WF-1000XM5", "Live Pro"},
                    new String[]{"Wireless", "ANC", "Over Ear", "In Ear", "True Wireless", "Studio", "Sport", "Hi-Res", "Pro", "Max"},
                    new String[]{"Bluetooth 5.3", "Noise Cancelling", "40h Battery", "Spatial Audio", "USB-C", "Deep Bass", "Multipoint", "Low Latency", "IPX5", "Foldable"},
                    new String[]{"for travel", "for calls", "for gym", "for gaming", "for studying", "for running", "under 2k", "under 5k", "under 10k", "under 25k"},
                    new String[]{"wireless headphones", "bluetooth earbuds", "noise cancelling headphones", "earphones", "neckband", "bluetooth speaker"},
                    1200, 38000
            ),
            new CategorySpec(
                    "Hair Care", "hair care",
                    new String[]{"L'Oreal", "Dove", "Tresemme", "Kerastase", "Minimalist", "Mamaearth", "BBlunt", "Moroccanoil", "Pantene", "Biotique"},
                    new String[]{"Elixir", "Keratin Smooth", "Intense Repair", "Anti-Hairfall", "Argan Oil", "Bond Repair", "Hydra Gloss", "Scalp Detox", "Silk Shine", "Curl Define"},
                    new String[]{"Shampoo", "Conditioner", "Hair Serum", "Hair Mask", "Hair Oil", "Leave-In Cream", "Scalp Tonic", "Heat Protectant", "Dry Shampoo"},
                    new String[]{"Sulfate Free", "Paraben Free", "250ml", "500ml", "With Keratin", "With Biotin", "With Argan Oil", "Frizz Control", "Color Safe", "Dermatologist Tested"},
                    new String[]{"for dry hair", "for frizzy hair", "for curly hair", "for hair fall", "for dandruff", "for oily scalp", "daily use", "under 500", "under 1k"},
                    new String[]{"anti dandruff shampoo", "hair growth serum", "frizz control conditioner", "sulfate free shampoo", "hair fall oil"},
                    250, 3800
            ),
            new CategorySpec(
                    "Skin Care", "skin care",
                    new String[]{"Cetaphil", "Minimalist", "La Roche-Posay", "CeraVe", "Neutrogena", "Plum", "Dot & Key", "The Ordinary", "Bioderma", "Nivea"},
                    new String[]{"Gentle Cleanser", "Hydra Gel", "Niacinamide 10%", "Salicylic Acid", "Vitamin C 15%", "Retinol Night", "Barrier Repair", "UV Fluid", "Hyaluronic Boost", "Ceramide Rich"},
                    new String[]{"Face Wash", "Moisturizer", "Sunscreen SPF 50", "Face Serum", "Toner", "Night Cream", "Micellar Water", "Lip Balm", "Under Eye Gel"},
                    new String[]{"Fragrance Free", "Non-Comedogenic", "PA++++", "50ml", "100ml", "Oil Free", "Matte Finish", "Hydrating", "Lightweight", "Sensitive Formula"},
                    new String[]{"for oily skin", "for dry skin", "for acne prone skin", "for sensitive skin", "for glowing skin", "for dark spots", "daily skincare", "under 500", "under 1k"},
                    new String[]{"sunscreen spf 50", "vitamin c serum", "niacinamide serum", "hydrating moisturizer", "gentle face wash"},
                    220, 3200
            ),
            new CategorySpec(
                    "Home Appliances", "home appliance",
                    new String[]{"Philips", "Dyson", "LG", "Samsung", "Bosch", "IFB", "Prestige", "Havells", "Bajaj", "Mi"},
                    new String[]{"AirFryer Pro", "V15 Detect", "Dual Inverter", "EcoBubble", "Serie 6", "Senator", "SmartCook", "AeroPure", "Instacook", "Robot Vacuum"},
                    new String[]{"Air Fryer", "Air Purifier", "Cordless Vacuum", "Microwave Oven", "Espresso Machine", "Induction Cooktop", "Water Purifier", "Mixer Grinder", "Smart Kettle", "Dishwasher"},
                    new String[]{"HEPA Filter", "Digital Display", "1500W", "2000W", "Wi-Fi Enabled", "Energy Saver", "Low Noise", "Stainless Steel", "Auto Clean", "Compact"},
                    new String[]{"for kitchen", "for bedroom", "for small family", "for allergies", "for healthy cooking", "energy efficient", "under 5k", "under 15k", "under 40k"},
                    new String[]{"kitchen air fryer", "hepa air purifier", "robot vacuum cleaner", "coffee maker", "induction stove"},
                    1800, 62000
            ),
            new CategorySpec(
                    "Wearables", "smartwatch",
                    new String[]{"Apple", "Samsung", "Garmin", "Fitbit", "Amazfit", "Noise", "Fire-Boltt", "OnePlus", "Huawei", "Fossil"},
                    new String[]{"Watch Series 10", "Galaxy Watch 7", "Forerunner 265", "Charge 6", "GTR 4", "ColorFit Ultra", "Visionary", "Watch 2R", "Watch GT 4", "Gen 6"},
                    new String[]{"Smartwatch", "Fitness Band", "GPS Watch", "Smart Ring", "Sport Watch", "Hybrid Watch"},
                    new String[]{"AMOLED", "Built-in GPS", "SpO2 Monitor", "Heart Rate", "5ATM Waterproof", "14-Day Battery", "Bluetooth Calling", "Titanium Case", "NFC Pay", "Sleep Tracking"},
                    new String[]{"for running", "for fitness", "for swimming", "for cycling", "for daily tracking", "under 3k", "under 10k", "under 30k"},
                    new String[]{"fitness tracker", "gps running watch", "amoled smartwatch", "bluetooth calling watch"},
                    1999, 58000
            ),
            new CategorySpec(
                    "Accessories", "accessory",
                    new String[]{"Logitech", "Keychron", "Anker", "Belkin", "Spigen", "SanDisk", "Samsung", "Razer", "UGREEN", "Portronics"},
                    new String[]{"MX Master 3S", "K2 Pro", "PowerCore", "BoostCharge", "Rugged Armor", "Extreme Pro", "T7 Shield", "DeathAdder", "Nexode", "Toad One"},
                    new String[]{"Wireless Mouse", "Mechanical Keyboard", "Power Bank", "GaN Charger", "USB-C Hub", "Portable SSD", "Laptop Stand", "Webcam 4K", "HDMI Cable", "Desk Mat"},
                    new String[]{"65W Fast Charge", "100W GaN", "20000mAh", "1TB NVMe", "2TB NVMe", "Ergonomic", "Hot-Swappable", "RGB Backlit", "Aluminum", "Silent Click"},
                    new String[]{"for macbook", "for laptop", "for office", "for gaming", "for travel", "for desk setup", "under 1k", "under 3k", "under 8k"},
                    new String[]{"ergonomic mouse", "wireless keyboard", "usb c hub", "fast charger", "external ssd", "laptop backpack"},
                    599, 18500
            )
    );

    private static final String[] INTENT_MODIFIERS = {
            "best", "top", "affordable", "budget", "premium", "latest", "compact", "durable", "lightweight", "popular"
    };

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
            "portable ssd 1tb usb-c"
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

        // 1. Generate core representative products across all 8 categories (~1,200 products)
        for (CategorySpec spec : CATEGORY_SPECS) {
            int catCount = 0;
            for (int bIdx = 0; bIdx < spec.brands.length; bIdx++) {
                String brand = spec.brands[bIdx];
                for (int sIdx = 0; sIdx < spec.series.length; sIdx++) {
                    String series = spec.series[sIdx];
                    String qualifier = spec.qualifiers[(bIdx * 3 + sIdx) % spec.qualifiers.length];
                    String variant = spec.variants[(bIdx * 5 + sIdx * 2) % spec.variants.length];
                    int priceRange = Math.max(100, spec.maxPriceInr - spec.minPriceInr);
                    int price = spec.minPriceInr + (random.nextInt(priceRange / 100 + 1) * 100);
                    String productName = brand + " " + series + " " + qualifier + " " + variant;

                    Product product = new Product(nextProductId++, productName, brand, spec.categoryName, price, true);
                    products.add(product);
                    catCount++;

                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, productName, product.id(), TermType.PRODUCT);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + series + " " + qualifier, product.id(), TermType.PRODUCT);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + series, product.id(), TermType.PRODUCT);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand, product.id(), TermType.BRAND);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + spec.singularLabel, product.id(), TermType.PHRASE);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.categoryName, product.id(), TermType.CATEGORY);
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, spec.singularLabel, product.id(), TermType.CATEGORY);
                }
            }
            productCountsByCategory.put(spec.categoryName, catCount);
        }

        // 2. Add curated showcase phrases mapped to relevant products
        for (String phrase : CURATED_SHOWCASE_PHRASES) {
            int matchedProductId = findBestProductIdForPhrase(products, phrase);
            addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, phrase, matchedProductId, TermType.PHRASE);
        }

        // 3. Add category aliases, brand+qualifier phrases, and intent-style multi-word phrases
        for (CategorySpec spec : CATEGORY_SPECS) {
            List<Product> categoryProducts = products.stream()
                    .filter(p -> p.category().equals(spec.categoryName))
                    .toList();
            if (categoryProducts.isEmpty()) {
                continue;
            }
            int idx = 0;
            for (String alias : spec.aliases) {
                int pid = categoryProducts.get(idx++ % categoryProducts.size()).id();
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, alias, pid, TermType.ALIAS);
                for (String brand : spec.brands) {
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + alias, pid, TermType.PHRASE);
                }
                for (String mod : INTENT_MODIFIERS) {
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, mod + " " + alias, pid, TermType.PHRASE);
                }
            }
            for (String brand : spec.brands) {
                for (String qualifier : spec.qualifiers) {
                    int pid = categoryProducts.get(idx++ % categoryProducts.size()).id();
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + qualifier + " " + spec.singularLabel, pid, TermType.PHRASE);
                    for (String useCase : spec.useCases) {
                        addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, brand + " " + spec.singularLabel + " " + useCase, pid, TermType.PHRASE);
                        if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                            break;
                        }
                    }
                    if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                        break;
                    }
                }
                if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                    break;
                }
            }
            if (uniqueTermsByNormalized.size() >= targetUniqueTerms) {
                break;
            }
        }

        // 4. Deterministically expand with rich multi-word product/variant/use-case phrases until targetUniqueTerms is reached
        int generationRound = 1;
        while (uniqueTermsByNormalized.size() < targetUniqueTerms) {
            int beforeRound = uniqueTermsByNormalized.size();
            for (CategorySpec spec : CATEGORY_SPECS) {
                List<Product> categoryProducts = products.stream()
                        .filter(p -> p.category().equals(spec.categoryName))
                        .toList();
                if (categoryProducts.isEmpty()) {
                    continue;
                }
                for (int i = 0; i < categoryProducts.size() && uniqueTermsByNormalized.size() < targetUniqueTerms; i++) {
                    Product p = categoryProducts.get(i);
                    String modifier = INTENT_MODIFIERS[(i + generationRound) % INTENT_MODIFIERS.length];
                    String qualifier = spec.qualifiers[(i * 3 + generationRound) % spec.qualifiers.length];
                    String variant = spec.variants[(i * 7 + generationRound * 2) % spec.variants.length];
                    String useCase = spec.useCases[(i * 5 + generationRound) % spec.useCases.length];
                    String alias = spec.aliases[(i + generationRound) % spec.aliases.length];

                    String candidatePhrase = switch (generationRound % 6) {
                        case 1 -> modifier + " " + p.brand() + " " + spec.singularLabel + " " + variant;
                        case 2 -> p.brand() + " " + qualifier + " " + variant + " " + useCase;
                        case 3 -> modifier + " " + alias + " " + variant + " " + useCase;
                        case 4 -> p.name() + " " + useCase;
                        case 5 -> p.brand() + " " + spec.categoryName + " " + qualifier + " edition " + (2022 + (generationRound % 5)) + " " + variant;
                        default -> p.brand() + " " + spec.singularLabel + " " + qualifier + " " + variant + " series " + (generationRound * 10 + (i % 99));
                    };
                    addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, candidatePhrase, p.id(), TermType.PHRASE);
                }
            }
            generationRound++;
            if (uniqueTermsByNormalized.size() == beforeRound) {
                // Guaranteed deterministic fallback for ultra-large benchmarks (e.g., 100k+)
                Product p = products.get(random.nextInt(products.size()));
                String suffix = "model " + generationRound + "-" + random.nextInt(1_000_000);
                addTerm(uniqueTermsByNormalized, rawTermCounter, nextTermId, p.name() + " " + suffix, p.id(), TermType.PRODUCT);
            }
        }

        // Sort dictionary canonically by normalizedText for deterministic dictionary-order linear scan
        List<SearchTerm> sortedDictionary = new ArrayList<>(uniqueTermsByNormalized.values());
        sortedDictionary.sort(Comparator.comparing(SearchTerm::normalizedText).thenComparingInt(SearchTerm::id));

        // Re-assign contiguous canonical 1-based IDs matching sorted dictionary order for clean indexing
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

    private static int findBestProductIdForPhrase(List<Product> products, String phrase) {
        String norm = TextNormalizer.normalize(phrase);
        String targetCategory = null;
        if (norm.contains("laptop")) targetCategory = "Laptops";
        else if (norm.contains("phone")) targetCategory = "Smartphones";
        else if (norm.contains("headphone") || norm.contains("earbud")) targetCategory = "Audio";
        else if (norm.contains("hair") || norm.contains("shampoo")) targetCategory = "Hair Care";
        else if (norm.contains("skin") || norm.contains("sunscreen") || norm.contains("vitamin c")) targetCategory = "Skin Care";
        else if (norm.contains("air fryer") || norm.contains("vacuum")) targetCategory = "Home Appliances";
        else if (norm.contains("smartwatch") || norm.contains("watch")) targetCategory = "Wearables";
        else if (norm.contains("mouse") || norm.contains("keyboard") || norm.contains("ssd")) targetCategory = "Accessories";

        if (targetCategory != null) {
            final String cat = targetCategory;
            return products.stream()
                    .filter(p -> p.category().equals(cat))
                    .findFirst()
                    .map(Product::id)
                    .orElse(products.get(0).id());
        }
        return products.get(0).id();
    }
}
