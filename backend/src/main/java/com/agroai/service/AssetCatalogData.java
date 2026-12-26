package com.agroai.service;

import com.agroai.model.AssetCatalogItem;
import com.agroai.model.AssetCategory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Data-driven catalog containing all 9 AgroAI agricultural asset categories.
 * Every asset carries a stable assetId, unit options, icon, and category metadata.
 */
public final class AssetCatalogData {

    private static final List<AssetCategory> CATEGORIES = List.of(
            new AssetCategory("land-infrastructure", "Land & Infrastructure", "domain", "Farm plots, greenhouses, ponds, storage, fencing, and roads", 1),
            new AssetCategory("machinery-equipment", "Agricultural Machinery & Equipment", "agriculture", "Tractors, tillers, harvesters, planters, sprayers, and dryers", 2),
            new AssetCategory("irrigation-water", "Irrigation & Water Management", "water_drop", "Pumps, sprinklers, drip systems, pipes, tanks, and valves", 3),
            new AssetCategory("iot-smart-farming", "IoT & Smart Farming", "sensors", "Soil/weather sensors, ESP32 nodes, gateways, solar, and controllers", 4),
            new AssetCategory("seeds-fertilizers", "Seeds, Fertilizers & Agricultural Inputs", "eco", "Seeds, organic/chemical fertilizers, compost, and crop protection", 5),
            new AssetCategory("livestock-poultry", "Livestock & Poultry", "pets", "Cattle, goats, poultry, feeders, incubators, and milking machines", 6),
            new AssetCategory("harvesting-storage", "Harvesting & Storage", "inventory_2", "Bins, cold storage, dryers, packaging, scales, crates, and bags", 7),
            new AssetCategory("transportation", "Transportation", "local_shipping", "Pickup trucks, trailers, trolleys, vans, cargo EVs, and hand carts", 8),
            new AssetCategory("safety-maintenance", "Safety & Maintenance", "health_and_safety", "Fire extinguishers, first aid, PPE, boots, gloves, and tool kits", 9)
    );

    private static final List<AssetCatalogItem> ITEMS;
    private static final Map<String, AssetCatalogItem> BY_ID;

    static {
        List<AssetCatalogItem> list = new ArrayList<>();

        // 1. Land & Infrastructure
        String c1 = "land-infrastructure";
        String n1 = "Land & Infrastructure";
        add(list, "ast_land_01", c1, n1, "Agricultural Land", "Cultivable farmland allocation", "landscape", "acre", List.of("acre", "hectare", "decimal"));
        add(list, "ast_land_02", c1, n1, "Farm Plots / Fields", "Demarcated field plot unit", "crop_free", "plot", List.of("plot", "unit"));
        add(list, "ast_land_03", c1, n1, "Greenhouses", "Controlled-environment greenhouse structure", "greenhouse", "unit", List.of("unit", "sqft"));
        add(list, "ast_land_04", c1, n1, "Polyhouses", "UV-protected polyhouse tunnel", "roofing", "unit", List.of("unit", "sqft"));
        add(list, "ast_land_05", c1, n1, "Nurseries", "Seedling nursery shade structure", "yard", "unit", List.of("unit"));
        add(list, "ast_land_06", c1, n1, "Irrigation Canals", "Water distribution channel", "water", "meter", List.of("meter", "ft"));
        add(list, "ast_land_07", c1, n1, "Water Reservoirs", "Storage reservoir for irrigation", "pool", "unit", List.of("unit"));
        add(list, "ast_land_08", c1, n1, "Farm Ponds", "Rainwater/aquaculture pond", "waves", "unit", List.of("unit"));
        add(list, "ast_land_09", c1, n1, "Storage Buildings", "On-farm dry storage building", "warehouse", "unit", List.of("unit"));
        add(list, "ast_land_10", c1, n1, "Warehouses", "Bulk crop warehouse facility", "store", "unit", List.of("unit"));
        add(list, "ast_land_11", c1, n1, "Cold Storage", "Temperature-controlled cold room", "ac_unit", "unit", List.of("unit"));
        add(list, "ast_land_12", c1, n1, "Fencing", "Perimeter protective fencing", "fence", "meter", List.of("meter", "roll"));
        add(list, "ast_land_13", c1, n1, "Farm Roads", "Internal access road material", "add_road", "meter", List.of("meter"));

        // 2. Agricultural Machinery & Equipment
        String c2 = "machinery-equipment";
        String n2 = "Agricultural Machinery & Equipment";
        add(list, "ast_mach_01", c2, n2, "Tractor", "Multi-purpose farm tractor", "agriculture", "unit", List.of("unit"));
        add(list, "ast_mach_02", c2, n2, "Power Tiller", "Walk-behind rotary tiller", "agriculture", "unit", List.of("unit"));
        add(list, "ast_mach_03", c2, n2, "Rotavator", "Tractor-mounted soil rotavator", "settings", "unit", List.of("unit"));
        add(list, "ast_mach_04", c2, n2, "Plough", "Primary tillage plough", "hardware", "unit", List.of("unit"));
        add(list, "ast_mach_05", c2, n2, "Cultivator", "Secondary tillage cultivator", "construction", "unit", List.of("unit"));
        add(list, "ast_mach_06", c2, n2, "Harvester", "Crop harvesting machine", "agriculture", "unit", List.of("unit"));
        add(list, "ast_mach_07", c2, n2, "Combine Harvester", "Integrated reaping and threshing combine", "precision_manufacturing", "unit", List.of("unit"));
        add(list, "ast_mach_08", c2, n2, "Seed Drill", "Precision row seed drill", "grain", "unit", List.of("unit"));
        add(list, "ast_mach_09", c2, n2, "Planter", "Mechanical crop planter", "yard", "unit", List.of("unit"));
        add(list, "ast_mach_10", c2, n2, "Sprayer Machine", "Knapsack or power sprayer", "cleaning_services", "unit", List.of("unit"));
        add(list, "ast_mach_11", c2, n2, "Thresher", "Grain threshing unit", "cyclone", "unit", List.of("unit"));
        add(list, "ast_mach_12", c2, n2, "Rice Transplanter", "Paddy seedling transplanter", "grass", "unit", List.of("unit"));
        add(list, "ast_mach_13", c2, n2, "Grain Dryer", "Mechanical grain moisture dryer", "air", "unit", List.of("unit"));
        add(list, "ast_mach_14", c2, n2, "Winnowing Machine", "Chaff separation winnowing fan", "mode_fan", "unit", List.of("unit"));

        // 3. Irrigation & Water Management
        String c3 = "irrigation-water";
        String n3 = "Irrigation & Water Management";
        add(list, "ast_irri_01", c3, n3, "Water Pump", "Centrifugal agricultural water pump", "water_pump", "unit", List.of("unit"));
        add(list, "ast_irri_02", c3, n3, "Submersible Pump", "Deep-well submersible pump", "water_drop", "unit", List.of("unit"));
        add(list, "ast_irri_03", c3, n3, "Solar Water Pump", "Solar-powered irrigation pump", "solar_power", "unit", List.of("unit"));
        add(list, "ast_irri_04", c3, n3, "Sprinkler System", "Overhead sprinkler kit", "sprinkler", "set", List.of("set", "unit"));
        add(list, "ast_irri_05", c3, n3, "Drip Irrigation System", "Water-saving drip line system", "water_drop", "set", List.of("set", "roll"));
        add(list, "ast_irri_06", c3, n3, "Irrigation Pipes", "PVC/HDPE delivery pipes", "plumbing", "meter", List.of("meter", "piece"));
        add(list, "ast_irri_07", c3, n3, "Water Storage Tank", "Elevated farm water tank", "propane_tank", "unit", List.of("unit"));
        add(list, "ast_irri_08", c3, n3, "Water Filter", "Screen/disc irrigation filter", "filter_alt", "unit", List.of("unit"));
        add(list, "ast_irri_09", c3, n3, "Valves", "Control and check valves", "valve", "piece", List.of("piece", "set"));

        // 4. IoT & Smart Farming
        String c4 = "iot-smart-farming";
        String n4 = "IoT & Smart Farming";
        add(list, "ast_iot_01", c4, n4, "Soil Moisture Sensor", "FC-28 / capacitive moisture sensor", "sensors", "piece", List.of("piece", "set"));
        add(list, "ast_iot_02", c4, n4, "Soil pH Sensor", "Analog/RS485 soil pH probe", "science", "piece", List.of("piece"));
        add(list, "ast_iot_03", c4, n4, "Soil Temperature Sensor", "Waterproof DS18B20 soil probe", "device_thermostat", "piece", List.of("piece"));
        add(list, "ast_iot_04", c4, n4, "Air Temperature Sensor", "Ambient canopy temperature sensor", "thermostat", "piece", List.of("piece"));
        add(list, "ast_iot_05", c4, n4, "Humidity Sensor", "Relative humidity sensor module", "humidity_percentage", "piece", List.of("piece"));
        add(list, "ast_iot_06", c4, n4, "Rain Sensor", "Surface rainfall detection sensor", "rainy", "piece", List.of("piece"));
        add(list, "ast_iot_07", c4, n4, "Water Level Sensor", "Ultrasonic/float tank level sensor", "water", "piece", List.of("piece"));
        add(list, "ast_iot_08", c4, n4, "Water Flow Sensor", "Inline pipe flow rate meter", "speed", "piece", List.of("piece"));
        add(list, "ast_iot_09", c4, n4, "ESP32 / Arduino", "Microcontroller telemetry node", "memory", "piece", List.of("piece", "kit"));
        add(list, "ast_iot_10", c4, n4, "IoT Gateway", "LoRaWAN/Wi-Fi field gateway", "router", "unit", List.of("unit"));
        add(list, "ast_iot_11", c4, n4, "GPS Module", "Field geolocation module", "location_on", "piece", List.of("piece"));
        add(list, "ast_iot_12", c4, n4, "Weather Station", "Multi-sensor microclimate station", "cloud", "unit", List.of("unit"));
        add(list, "ast_iot_13", c4, n4, "Solar Panel", "Node charging solar panel", "solar_power", "unit", List.of("unit"));
        add(list, "ast_iot_14", c4, n4, "Battery Backup", "LiFePO4/Li-ion field battery", "battery_charging_full", "unit", List.of("unit"));
        add(list, "ast_iot_15", c4, n4, "Smart Irrigation Controller", "Automated relay pump controller", "smart_button", "unit", List.of("unit"));

        // 5. Seeds, Fertilizers & Agricultural Inputs
        String c5 = "seeds-fertilizers";
        String n5 = "Seeds, Fertilizers & Agricultural Inputs";
        add(list, "ast_inp_01", c5, n5, "Rice Seeds", "Certified paddy seed stock", "grass", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_02", c5, n5, "Wheat Seeds", "High-yield wheat seeds", "grain", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_03", c5, n5, "Maize Seeds", "Hybrid maize seed packs", "eco", "kg", List.of("kg", "packet"));
        add(list, "ast_inp_04", c5, n5, "Potato Seeds", "Disease-free seed tubers", "spa", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_05", c5, n5, "Tomato Seeds", "Hybrid tomato seed packets", "nutrition", "packet", List.of("packet", "gram"));
        add(list, "ast_inp_06", c5, n5, "Vegetable Seeds", "Assorted seasonal vegetable seeds", "local_florist", "packet", List.of("packet", "kg"));
        add(list, "ast_inp_07", c5, n5, "Organic Fertilizer", "Bio-organic soil amendment", "compost", "bag", List.of("bag", "kg"));
        add(list, "ast_inp_08", c5, n5, "Urea", "Nitrogen fertilizer (Urea)", "science", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_09", c5, n5, "TSP", "Triple Super Phosphate", "science", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_10", c5, n5, "DAP", "Di-Ammonium Phosphate", "science", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_11", c5, n5, "MOP", "Muriate of Potash", "science", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_12", c5, n5, "Compost", "Decomposed organic compost", "recycling", "kg", List.of("kg", "bag"));
        add(list, "ast_inp_13", c5, n5, "Pesticides", "Broad-spectrum crop pesticide", "bug_report", "liter", List.of("liter", "bottle"));
        add(list, "ast_inp_14", c5, n5, "Herbicides", "Weed control herbicide", "grass", "liter", List.of("liter", "bottle"));
        add(list, "ast_inp_15", c5, n5, "Fungicides", "Fungal disease treatment", "shield", "kg", List.of("kg", "liter", "packet"));
        add(list, "ast_inp_16", c5, n5, "Insecticides", "Insect pest control agent", "pest_control", "liter", List.of("liter", "bottle"));

        // 6. Livestock & Poultry
        String c6 = "livestock-poultry";
        String n6 = "Livestock & Poultry";
        add(list, "ast_live_01", c6, n6, "Cattle", "Farm cattle stock", "pets", "head", List.of("head"));
        add(list, "ast_live_02", c6, n6, "Dairy Cows", "Milk-producing dairy cows", "pets", "head", List.of("head"));
        add(list, "ast_live_03", c6, n6, "Goats", "Goat livestock stock", "pets", "head", List.of("head"));
        add(list, "ast_live_04", c6, n6, "Sheep", "Sheep livestock stock", "pets", "head", List.of("head"));
        add(list, "ast_live_05", c6, n6, "Buffalo", "Buffalo draft/dairy stock", "pets", "head", List.of("head"));
        add(list, "ast_live_06", c6, n6, "Chickens", "Broiler/layer chickens", "egg", "bird", List.of("bird"));
        add(list, "ast_live_07", c6, n6, "Ducks", "Poultry duck flock", "egg", "bird", List.of("bird"));
        add(list, "ast_live_08", c6, n6, "Turkeys", "Turkey poultry stock", "egg", "bird", List.of("bird"));
        add(list, "ast_live_09", c6, n6, "Poultry Feeders", "Automated/manual feed trays", "restaurant", "piece", List.of("piece", "set"));
        add(list, "ast_live_10", c6, n6, "Water Dispensers", "Poultry drinker dispensers", "water_drop", "piece", List.of("piece", "set"));
        add(list, "ast_live_11", c6, n6, "Incubators", "Egg hatching incubator unit", "thermostat", "unit", List.of("unit"));
        add(list, "ast_live_12", c6, n6, "Milking Machines", "Portable dairy milking unit", "local_drink", "unit", List.of("unit"));

        // 7. Harvesting & Storage
        String c7 = "harvesting-storage";
        String n7 = "Harvesting & Storage";
        add(list, "ast_stor_01", c7, n7, "Grain Storage Bins", "Airtight grain silo bins", "inventory_2", "unit", List.of("unit"));
        add(list, "ast_stor_02", c7, n7, "Rice Storage Containers", "Moisture-proof rice drums", "inventory", "unit", List.of("unit"));
        add(list, "ast_stor_03", c7, n7, "Cold Storage Units", "Modular produce cooling unit", "ac_unit", "unit", List.of("unit"));
        add(list, "ast_stor_04", c7, n7, "Refrigerators", "Agricultural sample/produce fridge", "kitchen", "unit", List.of("unit"));
        add(list, "ast_stor_05", c7, n7, "Drying Machines", "Produce dehydration dryer", "wb_sunny", "unit", List.of("unit"));
        add(list, "ast_stor_06", c7, n7, "Packaging Machines", "Bag sealing and packing machine", "package_2", "unit", List.of("unit"));
        add(list, "ast_stor_07", c7, n7, "Weighing Scales", "Digital platform crop scale", "scale", "unit", List.of("unit"));
        add(list, "ast_stor_08", c7, n7, "Plastic Crates", "Stackable harvest crates", "inventory_2", "piece", List.of("piece", "bundle"));
        add(list, "ast_stor_09", c7, n7, "Storage Bags", "Jute/PP grain storage sacks", "shopping_bag", "piece", List.of("piece", "bundle"));
        add(list, "ast_stor_10", c7, n7, "Transport Vehicles", "Harvest haulage unit", "local_shipping", "unit", List.of("unit"));

        // 8. Transportation
        String c8 = "transportation";
        String n8 = "Transportation";
        add(list, "ast_trns_01", c8, n8, "Agricultural Pickup Truck", "Light farm pickup vehicle", "local_shipping", "unit", List.of("unit"));
        add(list, "ast_trns_02", c8, n8, "Tractor Trailer", "Heavy-duty tractor trailer", "rv_hookup", "unit", List.of("unit"));
        add(list, "ast_trns_03", c8, n8, "Farm Trolley", "Towable crop trolley", "shopping_cart", "unit", List.of("unit"));
        add(list, "ast_trns_04", c8, n8, "Mini Truck", "Small cargo transport truck", "local_shipping", "unit", List.of("unit"));
        add(list, "ast_trns_05", c8, n8, "Delivery Van", "Covered produce delivery van", "airport_shuttle", "unit", List.of("unit"));
        add(list, "ast_trns_06", c8, n8, "Electric Cargo Vehicle", "Zero-emission farm EV cargo", "electric_rickshaw", "unit", List.of("unit"));
        add(list, "ast_trns_07", c8, n8, "Hand Cart", "Manual push cart for plots", "trolley", "unit", List.of("unit"));

        // 9. Safety & Maintenance
        String c9 = "safety-maintenance";
        String n9 = "Safety & Maintenance";
        add(list, "ast_safe_01", c9, n9, "Fire Extinguishers", "ABC dry chemical extinguisher", "fire_extinguisher", "unit", List.of("unit"));
        add(list, "ast_safe_02", c9, n9, "First Aid Kits", "Emergency field medical kit", "medical_services", "kit", List.of("kit"));
        add(list, "ast_safe_03", c9, n9, "Protective Clothing", "Chemical-resistant coveralls", "checkroom", "set", List.of("set", "piece"));
        add(list, "ast_safe_04", c9, n9, "Safety Gloves", "Heavy-duty rubber/leather gloves", "front_hand", "pair", List.of("pair", "box"));
        add(list, "ast_safe_05", c9, n9, "Masks", "Respirator and dust masks", "masks", "piece", List.of("piece", "box"));
        add(list, "ast_safe_06", c9, n9, "Boots", "Waterproof mud/safety boots", "hiking", "pair", List.of("pair"));
        add(list, "ast_safe_07", c9, n9, "Tool Kits", "Mechanics & irrigation repair kit", "build", "kit", List.of("kit"));
        add(list, "ast_safe_08", c9, n9, "Repair Equipment", "Spare parts and welding/repair gear", "handyman", "set", List.of("set", "unit"));

        ITEMS = Collections.unmodifiableList(list);
        Map<String, AssetCatalogItem> map = new LinkedHashMap<>();
        for (AssetCatalogItem item : list) {
            map.put(item.getAssetId(), item);
        }
        BY_ID = Collections.unmodifiableMap(map);
    }

    private AssetCatalogData() {}

    private static void add(
            List<AssetCatalogItem> list,
            String id,
            String categoryId,
            String categoryName,
            String name,
            String description,
            String icon,
            String defaultUnit,
            List<String> allowedUnits
    ) {
        list.add(new AssetCatalogItem(id, categoryId, categoryName, name, description, null, icon, defaultUnit, allowedUnits, true));
    }

    public static List<AssetCategory> getCategories() {
        return CATEGORIES;
    }

    public static List<AssetCatalogItem> getAllItems() {
        return ITEMS;
    }

    public static AssetCatalogItem findById(String assetId) {
        return assetId == null ? null : BY_ID.get(assetId);
    }
}
