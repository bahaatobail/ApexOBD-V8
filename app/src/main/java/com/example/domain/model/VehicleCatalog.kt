package com.example.domain.model

/**
 * Rich multi-brand vehicle profile catalog inspired by Car Scanner ELM OBD2 Pro.
 * Covers major global brands, body types, fuel types, CAN/ISO protocols, and realistic limits.
 */
data class CatalogVehicle(
    val id: String,
    val brand: String,
    val model: String,
    val bodyType: String,
    val fuelType: String,
    val yearRange: String,
    val engine: String,
    val protocol: String,
    val protocolCode: String,
    val redlineRpm: Int,
    val shiftLightRpm: Int,
    val maxSpeedKmh: Int,
    val ecmAddress: String = "0x7E8",
    val tcmAddress: String = "0x7E9",
    val scmAddress: String = "0x7EA"
) {
    fun toProfile(): VehicleProfile = VehicleProfile(
        id = id,
        name = "$brand $model",
        yearRange = yearRange,
        engine = "$engine · $bodyType · $fuelType",
        protocol = protocol,
        protocolCode = protocolCode,
        redlineRpm = redlineRpm,
        shiftLightRpm = shiftLightRpm,
        maxSpeedKmh = maxSpeedKmh,
        ecmAddress = ecmAddress,
        tcmAddress = tcmAddress,
        scmAddress = scmAddress,
        isDefault = id == "hyundai_ix35_lm"
    )
}

object VehicleCatalog {
    const val CAN_11 = "ISO 15765-4 CAN (11-bit, 500 kbps)"
    const val CAN_29 = "ISO 15765-4 CAN (29-bit, 500 kbps)"
    const val AUTO = "Auto Protocol Detect (ATSP0)"
    const val KWP_FAST = "ISO 14230-4 KWP Fast Init (ATSP5)"
    const val ISO_9141 = "ISO 9141-2 Legacy (ATSP3)"

    val ALL: List<CatalogVehicle> = listOf(
        // Hyundai
        CatalogVehicle("hyundai_ix35_lm", "Hyundai", "ix35 LM", "SUV", "Petrol", "2010–2015", "2.0 / 2.4 MPI", CAN_11, "ATSP6", 6500, 5800, 200),
        CatalogVehicle("hyundai_tucson_tl", "Hyundai", "Tucson TL", "SUV", "Petrol", "2016–2020", "2.0 GDI / 1.6T", CAN_11, "ATSP6", 6500, 5900, 210),
        CatalogVehicle("hyundai_tucson_nx4", "Hyundai", "Tucson NX4", "SUV", "Hybrid", "2021–2026", "1.6T Hybrid", CAN_11, "ATSP6", 6200, 5600, 210),
        CatalogVehicle("hyundai_santafe_tm", "Hyundai", "Santa Fe", "SUV", "Diesel", "2013–2024", "2.2 CRDi / 2.4 GDI", CAN_11, "ATSP6", 5000, 4400, 220),
        CatalogVehicle("hyundai_elantra", "Hyundai", "Elantra / Avante", "Sedan", "Petrol", "2011–2025", "1.6 / 2.0 MPI", CAN_11, "ATSP6", 6500, 5900, 215),
        CatalogVehicle("hyundai_sonata", "Hyundai", "Sonata", "Sedan", "Petrol", "2010–2025", "2.4 GDI / 2.5 MPI", CAN_11, "ATSP6", 6600, 5900, 230),
        CatalogVehicle("hyundai_accent", "Hyundai", "Accent", "Hatchback", "Petrol", "2011–2024", "1.4 / 1.6 MPI", CAN_11, "ATSP6", 6500, 5800, 195),

        // Kia
        CatalogVehicle("kia_sportage", "Kia", "Sportage", "SUV", "Petrol", "2011–2025", "2.0 MPI / 1.6T", CAN_11, "ATSP6", 6500, 5800, 210),
        CatalogVehicle("kia_sorento", "Kia", "Sorento", "SUV", "Diesel", "2010–2025", "2.2 CRDi / 3.5 V6", CAN_11, "ATSP6", 5000, 4400, 220),
        CatalogVehicle("kia_cerato", "Kia", "Cerato / Forte", "Sedan", "Petrol", "2013–2024", "1.6 / 2.0 MPI", CAN_11, "ATSP6", 6500, 5900, 210),
        CatalogVehicle("kia_rio", "Kia", "Rio", "Hatchback", "Petrol", "2012–2024", "1.4 / 1.6 MPI", CAN_11, "ATSP6", 6400, 5700, 190),
        CatalogVehicle("kia_k5", "Kia", "Optima / K5", "Sedan", "Turbo", "2015–2025", "2.0 / 1.6T-GDI", CAN_11, "ATSP6", 6600, 6000, 240),

        // Toyota
        CatalogVehicle("toyota_corolla", "Toyota", "Corolla", "Sedan", "Petrol", "2008–2026", "1.6 / 1.8 / 2.0", CAN_11, "ATSP6", 6600, 6000, 210),
        CatalogVehicle("toyota_camry", "Toyota", "Camry", "Sedan", "Hybrid", "2009–2026", "2.5 / 2.5 Hybrid", CAN_11, "ATSP6", 6400, 5800, 225),
        CatalogVehicle("toyota_rav4", "Toyota", "RAV4", "SUV", "Petrol", "2010–2026", "2.0 / 2.5 AWD", CAN_11, "ATSP6", 6400, 5800, 210),
        CatalogVehicle("toyota_hilux", "Toyota", "Hilux", "Pickup", "Diesel", "2012–2025", "2.4 / 2.8 D-4D", CAN_11, "ATSP6", 4600, 4000, 195),
        CatalogVehicle("toyota_prado", "Toyota", "Land Cruiser Prado", "SUV", "Diesel", "2010–2025", "2.8D / 4.0 V6", CAN_11, "ATSP6", 5200, 4600, 200),
        CatalogVehicle("toyota_yaris", "Toyota", "Yaris", "Hatchback", "Petrol", "2008–2025", "1.3 / 1.5 VVT-i", CAN_11, "ATSP6", 6400, 5700, 190),

        // Honda
        CatalogVehicle("honda_civic", "Honda", "Civic", "Sedan", "Turbo", "2012–2026", "1.8 i-VTEC / 1.5T", CAN_29, "ATSP7", 6800, 6100, 230),
        CatalogVehicle("honda_accord", "Honda", "Accord", "Sedan", "Petrol", "2010–2025", "2.4 / 1.5T / 2.0T", CAN_29, "ATSP7", 6800, 6100, 240),
        CatalogVehicle("honda_crv", "Honda", "CR-V", "SUV", "Petrol", "2010–2026", "2.0 / 2.4 / 1.5T", CAN_29, "ATSP7", 6600, 6000, 210),
        CatalogVehicle("honda_hrv", "Honda", "HR-V", "SUV", "Petrol", "2015–2025", "1.5 / 1.8 i-VTEC", CAN_29, "ATSP7", 6600, 5900, 200),

        // Nissan
        CatalogVehicle("nissan_qashqai", "Nissan", "Qashqai", "SUV", "Petrol", "2010–2025", "1.6 / 2.0 / 1.3T", CAN_11, "ATSP6", 6500, 5800, 210),
        CatalogVehicle("nissan_xtrail", "Nissan", "X-Trail / Rogue", "SUV", "Petrol", "2014–2025", "2.0 / 2.5 CVT", CAN_11, "ATSP6", 6400, 5800, 210),
        CatalogVehicle("nissan_patrol", "Nissan", "Patrol", "SUV", "Petrol", "2010–2025", "4.0 V6 / 5.6 V8", CAN_11, "ATSP6", 6200, 5600, 220),
        CatalogVehicle("nissan_altima", "Nissan", "Altima", "Sedan", "Petrol", "2013–2025", "2.5 / 2.0 VC-T", CAN_11, "ATSP6", 6500, 5900, 230),

        // Volkswagen & Skoda & Audi
        CatalogVehicle("vw_golf", "Volkswagen", "Golf Mk7 / Mk8", "Hatchback", "Turbo", "2013–2025", "1.4 / 1.5 / 2.0 TSI", CAN_11, "ATSP6", 6500, 5900, 250),
        CatalogVehicle("vw_tiguan", "Volkswagen", "Tiguan", "SUV", "Turbo", "2012–2025", "1.4 / 2.0 TSI / TDI", CAN_11, "ATSP6", 6400, 5800, 230),
        CatalogVehicle("vw_passat", "Volkswagen", "Passat", "Sedan", "Diesel", "2011–2024", "2.0 TDI / 1.8 TSI", CAN_11, "ATSP6", 5200, 4600, 240),
        CatalogVehicle("skoda_octavia", "Skoda", "Octavia", "Sedan", "Turbo", "2013–2025", "1.4 / 1.5 TSI / 2.0 TDI", CAN_11, "ATSP6", 6400, 5800, 240),
        CatalogVehicle("audi_a4", "Audi", "A4 / A6", "Sedan", "Turbo", "2012–2025", "2.0 TFSI / TDI", CAN_11, "ATSP6", 6800, 6200, 250),
        CatalogVehicle("audi_q5", "Audi", "Q5", "SUV", "Turbo", "2013–2025", "2.0 TFSI Quattro", CAN_11, "ATSP6", 6700, 6100, 245),

        // BMW & Mercedes
        CatalogVehicle("bmw_3series", "BMW", "3 Series", "Sedan", "Turbo", "2012–2025", "320i / 330i B48", CAN_11, "ATSP6", 7000, 6400, 250),
        CatalogVehicle("bmw_x5", "BMW", "X3 / X5", "SUV", "Turbo", "2012–2025", "xDrive30i / 40i", CAN_11, "ATSP6", 6800, 6200, 250),
        CatalogVehicle("mb_cclass", "Mercedes-Benz", "C-Class / E-Class", "Sedan", "Turbo", "2012–2025", "C200 / C300 / E300", CAN_11, "ATSP6", 6600, 6000, 250),
        CatalogVehicle("mb_glc", "Mercedes-Benz", "GLC / GLE", "SUV", "Turbo", "2016–2025", "GLC300 / GLE350", CAN_11, "ATSP6", 6500, 5900, 245),

        // Ford & Chevrolet & Jeep
        CatalogVehicle("ford_focus", "Ford", "Focus / Escape", "Hatchback", "Turbo", "2011–2024", "1.5 / 2.0 EcoBoost", CAN_11, "ATSP6", 6600, 6000, 230),
        CatalogVehicle("ford_f150", "Ford", "F-150 / Ranger", "Pickup", "Turbo", "2015–2025", "2.7 / 3.5 EcoBoost", CAN_11, "ATSP6", 6000, 5400, 200),
        CatalogVehicle("chevy_cruze", "Chevrolet", "Cruze / Malibu", "Sedan", "Turbo", "2011–2024", "1.4 / 1.5 / 2.0T", CAN_11, "ATSP6", 6500, 5900, 225),
        CatalogVehicle("chevy_tahoe", "Chevrolet", "Tahoe / Silverado", "SUV", "Petrol", "2014–2025", "5.3 / 6.2 V8", CAN_11, "ATSP6", 5800, 5300, 200),
        CatalogVehicle("jeep_cherokee", "Jeep", "Grand Cherokee / Wrangler", "SUV", "Petrol", "2011–2025", "3.6 Pentastar V6", CAN_11, "ATSP6", 6400, 5800, 210),

        // Mazda, Subaru, Mitsubishi, Peugeot, Renault, Volvo
        CatalogVehicle("mazda_cx5", "Mazda", "CX-5 / Mazda3", "SUV", "Petrol", "2013–2025", "2.0 / 2.5 SkyActiv-G", CAN_11, "ATSP6", 6500, 5900, 220),
        CatalogVehicle("subaru_forester", "Subaru", "Forester / Outback", "SUV", "Petrol", "2013–2025", "2.0 / 2.5 Boxer", CAN_11, "ATSP6", 6500, 5900, 215),
        CatalogVehicle("mitsu_pajero", "Mitsubishi", "Outlander / Pajero", "SUV", "Petrol", "2010–2024", "2.4 / 3.0 / 3.8", CAN_11, "ATSP6", 6200, 5600, 205),
        CatalogVehicle("peugeot_3008", "Peugeot", "3008 / 2008", "SUV", "Turbo", "2016–2025", "1.2 PureTech / 1.6 THP", CAN_11, "ATSP6", 6300, 5700, 215),
        CatalogVehicle("renault_duster", "Renault", "Duster / Megane", "SUV", "Petrol", "2012–2025", "1.6 / 2.0 / 1.3 TCe", CAN_11, "ATSP6", 6400, 5800, 200),
        CatalogVehicle("volvo_xc60", "Volvo", "XC60 / XC90", "SUV", "Hybrid", "2015–2025", "2.0 T5 / T6 / B5", CAN_11, "ATSP6", 6500, 5900, 230),

        // Generic OBD-II Protocols
        CatalogVehicle("generic_auto", "Generic OBD-II", "Auto Protocol", "Universal", "Any", "1996–Present", "Auto-Detect (ATSP0)", AUTO, "ATSP0", 6500, 5800, 240),
        CatalogVehicle("generic_can_11", "Generic OBD-II", "CAN 11-bit", "Universal", "Any", "2008–Present", "CAN 500 kbps (ATSP6)", CAN_11, "ATSP6", 6500, 5800, 240),
        CatalogVehicle("generic_can_29", "Generic OBD-II", "CAN 29-bit", "Universal", "Any", "2008–Present", "CAN 29-bit (ATSP7)", CAN_29, "ATSP7", 6500, 5800, 240),
        CatalogVehicle("generic_kwp", "Generic OBD-II", "Older KWP2000", "Universal", "Any", "2001–2008", "KWP Fast (ATSP5)", KWP_FAST, "ATSP5", 6500, 5800, 220),
        CatalogVehicle("generic_iso9141", "Generic OBD-II", "Legacy ISO 9141", "Universal", "Any", "1996–2007", "ISO 9141-2 (ATSP3)", ISO_9141, "ATSP3", 6500, 5800, 210)
    )

    val BRANDS: List<String> = listOf("All") + ALL.map { it.brand }.distinct()

    val SENSOR_CATALOG: List<SensorCatalogItem> = listOf(
        SensorCatalogItem("010C", "Engine RPM", "RPM", "Engine", "Crankshaft rotational speed"),
        SensorCatalogItem("010D", "Vehicle Speed", "SPD", "Motion", "Wheel/transmission speed sensor"),
        SensorCatalogItem("0105", "Coolant Temperature", "ECT", "Thermal", "Engine coolant temp"),
        SensorCatalogItem("0104", "Calculated Engine Load", "LOAD", "Engine", "Airflow vs peak load"),
        SensorCatalogItem("0111", "Throttle Position", "TPS", "Air / Fuel", "Throttle plate opening"),
        SensorCatalogItem("0106", "Short Term Fuel Trim B1", "STFT", "Air / Fuel", "Immediate ECU fuel correction"),
        SensorCatalogItem("0107", "Long Term Fuel Trim B1", "LTFT", "Air / Fuel", "Learned long-term fuel trim"),
        SensorCatalogItem("010B", "Intake Manifold Pressure", "MAP", "Air / Fuel", "Vacuum / boost pressure"),
        SensorCatalogItem("0110", "Mass Air Flow Rate", "MAF", "Air / Fuel", "Measured intake airflow"),
        SensorCatalogItem("010E", "Ignition Timing Advance", "IGN", "Engine", "Spark advance before TDC"),
        SensorCatalogItem("010F", "Intake Air Temperature", "IAT", "Thermal", "Air temperature entering manifold"),
        SensorCatalogItem("0114", "O2 Sensor Bank 1 S1", "O2S1", "Emissions", "Upstream oxygen sensor voltage"),
        SensorCatalogItem("0115", "O2 Sensor Bank 1 S2", "O2S2", "Emissions", "Downstream catalyst O2 voltage"),
        SensorCatalogItem("0124", "Wideband O2 B1S1 (V)", "WBO2 S1", "Emissions", "Upstream AFR lambda & voltage"),
        SensorCatalogItem("0125", "Wideband O2 B1S2 (V)", "WBO2 S2", "Emissions", "Downstream AFR lambda & voltage"),
        SensorCatalogItem("0134", "Wideband O2 B1S1 (mA)", "WBO2 S1", "Emissions", "Upstream AFR lambda & current"),
        SensorCatalogItem("0135", "Wideband O2 B1S2 (mA)", "WBO2 S2", "Emissions", "Downstream AFR lambda & current"),
        SensorCatalogItem("0142", "Control Module Voltage", "ECM V", "Electrical", "ECU supply battery voltage"),
        SensorCatalogItem("ATRV", "Adapter Battery Voltage", "BATT", "Electrical", "Voltage read at OBD port"),
        SensorCatalogItem("011F", "Engine Run Time", "RUN", "Trip", "Time since engine started"),
        SensorCatalogItem("0123", "Fuel Rail Pressure", "FRP", "Air / Fuel", "High-pressure fuel rail"),
        SensorCatalogItem("012C", "Commanded EGR", "EGR", "Emissions", "Exhaust gas recirculation %"),
        SensorCatalogItem("012F", "Fuel Tank Level", "FUEL", "Trip", "Fuel tank percentage"),
        SensorCatalogItem("0131", "Distance Since Clear", "DIST", "Trip", "Distance driven since reset"),
        SensorCatalogItem("0133", "Barometric Pressure", "BARO", "Air / Fuel", "Ambient atmospheric pressure"),
        SensorCatalogItem("0146", "Ambient Air Temp", "AMB", "Thermal", "Outside air temperature"),
        SensorCatalogItem("015C", "Engine Oil Temp", "OIL", "Thermal", "Lubrication oil temperature")
    )
}
