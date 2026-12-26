package com.example.obd

import com.example.domain.model.DtcSeverity

data class DtcInfo(
    val description: String,
    val severity: DtcSeverity,
    val possibleCauses: String
)

object DtcDictionary {
    private val codes = mapOf(
        "P0100" to DtcInfo("Mass or Volume Air Flow Circuit Malfunction", DtcSeverity.WARNING, "Dirty MAF sensor, damaged wiring harness, or vacuum leak."),
        "P0101" to DtcInfo("Mass or Volume Air Flow Circuit Range/Performance", DtcSeverity.WARNING, "Contaminated MAF hot-wire, clogged air filter, or torn intake boot."),
        "P0106" to DtcInfo("Manifold Absolute Pressure / Barometric Pressure Range", DtcSeverity.WARNING, "MAP sensor drift, vacuum hose crack, or dirty throttle body."),
        "P0113" to DtcInfo("Intake Air Temperature Sensor 1 Circuit High", DtcSeverity.WARNING, "Unplugged IAT sensor, open wiring, or failed thermistor."),
        "P0118" to DtcInfo("Engine Coolant Temperature Sensor 1 Circuit High", DtcSeverity.CRITICAL, "Failed ECT sensor, open circuit, or corroded connector."),
        "P0128" to DtcInfo("Coolant Thermostat Below Regulating Temperature", DtcSeverity.INFO, "Stuck-open thermostat, low coolant level, or faulty ECT reading."),
        "P0130" to DtcInfo("O2 Sensor Circuit Malfunction (Bank 1, Sensor 1)", DtcSeverity.WARNING, "Aging upstream oxygen sensor, exhaust leak before cat, or wiring."),
        "P0133" to DtcInfo("O2 Sensor Circuit Slow Response (Bank 1, Sensor 1)", DtcSeverity.WARNING, "Sluggish upstream O2 sensor or exhaust leak near manifold."),
        "P0135" to DtcInfo("O2 Sensor Heater Circuit Malfunction (Bank 1, Sensor 1)", DtcSeverity.WARNING, "Blown O2 heater fuse, open heater element, or connector fault."),
        "P0136" to DtcInfo("O2 Sensor Circuit Malfunction (Bank 1, Sensor 2)", DtcSeverity.INFO, "Downstream O2 sensor failure or damaged wiring under floor."),
        "P0141" to DtcInfo("O2 Sensor Heater Circuit Malfunction (Bank 1, Sensor 2)", DtcSeverity.INFO, "Open downstream O2 heater coil or relay issue."),
        "P0171" to DtcInfo("System Too Lean (Bank 1)", DtcSeverity.WARNING, "Unmetered intake vacuum leak, weak fuel pump, dirty injectors, or biased MAF."),
        "P0172" to DtcInfo("System Too Rich (Bank 1)", DtcSeverity.WARNING, "Leaking fuel injector, high fuel pressure, stuck purge valve, or faulty O2."),
        "P0174" to DtcInfo("System Too Lean (Bank 2)", DtcSeverity.WARNING, "Intake leak, MAF contamination, or fuel delivery restriction."),
        "P0300" to DtcInfo("Random/Multiple Cylinder Misfire Detected", DtcSeverity.CRITICAL, "Worn spark plugs, failing ignition coils, vacuum leak, or low compression."),
        "P0301" to DtcInfo("Cylinder 1 Misfire Detected", DtcSeverity.CRITICAL, "Coil pack #1, spark plug #1, or cylinder 1 fuel injector."),
        "P0302" to DtcInfo("Cylinder 2 Misfire Detected", DtcSeverity.CRITICAL, "Coil pack #2, spark plug #2, or cylinder 2 fuel injector."),
        "P0303" to DtcInfo("Cylinder 3 Misfire Detected", DtcSeverity.CRITICAL, "Coil pack #3, spark plug #3, or cylinder 3 fuel injector."),
        "P0304" to DtcInfo("Cylinder 4 Misfire Detected", DtcSeverity.CRITICAL, "Coil pack #4, spark plug #4, or cylinder 4 fuel injector."),
        "P0335" to DtcInfo("Crankshaft Position Sensor A Circuit Malfunction", DtcSeverity.CRITICAL, "Failed CKP sensor (common on Hyundai Theta/Nu engines) or wiring."),
        "P0340" to DtcInfo("Camshaft Position Sensor A Circuit (Bank 1)", DtcSeverity.CRITICAL, "CMP sensor fault, CVVT solenoid issue, or timing chain stretch."),
        "P0401" to DtcInfo("Exhaust Gas Recirculation Flow Insufficient", DtcSeverity.INFO, "Carbon-clogged EGR passages or sticking EGR valve."),
        "P0420" to DtcInfo("Catalyst System Efficiency Below Threshold (Bank 1)", DtcSeverity.WARNING, "Degraded three-way catalytic converter, exhaust flange leak, or drifting rear O2."),
        "P0442" to DtcInfo("Evaporative Emission Control System Leak (Small)", DtcSeverity.INFO, "Loose fuel cap, cracked EVAP hose, or weeping purge solenoid."),
        "P0455" to DtcInfo("Evaporative Emission Control System Leak (Large)", DtcSeverity.INFO, "Missing/loose gas cap or disconnected EVAP canister line."),
        "P0507" to DtcInfo("Idle Air Control System RPM Higher Than Expected", DtcSeverity.INFO, "Dirty throttle plate, intake vacuum leak, or IAC valve binding."),
        "P0562" to DtcInfo("System Voltage Low", DtcSeverity.WARNING, "Aging battery, weak alternator output, or corroded ground strap."),
        "P0606" to DtcInfo("ECM / PCM Processor Fault", DtcSeverity.CRITICAL, "Internal controller fault or unstable supply voltage."),
        "P0700" to DtcInfo("Transmission Control System Malfunction (MIL Request)", DtcSeverity.WARNING, "Check TCM (0x7E9) for specific shift solenoid or speed sensor codes."),
        "P0713" to DtcInfo("Transmission Fluid Temperature Sensor A High", DtcSeverity.WARNING, "Low/overheated ATF or faulty TCM temperature thermistor."),
        "P0741" to DtcInfo("Torque Converter Clutch Circuit Performance / Stuck Off", DtcSeverity.WARNING, "TCC lockup solenoid wear or degraded transmission fluid."),
        "C1201" to DtcInfo("ABS / Wheel Speed Sensor Circuit Fault", DtcSeverity.WARNING, "Damaged tone ring, debris on sensor, or harness break."),
        "U0100" to DtcInfo("Lost Communication with ECM / PCM A", DtcSeverity.CRITICAL, "CAN-bus wiring fault, blown fuse, or terminating resistor issue."),
        "U0101" to DtcInfo("Lost Communication with TCM", DtcSeverity.CRITICAL, "CAN-bus interruption to transmission module (0x7E9).")
    )

    private val midNames = mapOf(
        0x01 to "O2 Sensor Bank 1 – Sensor 1",
        0x02 to "O2 Sensor Bank 1 – Sensor 2",
        0x05 to "O2 Sensor Bank 2 – Sensor 1",
        0x21 to "Catalyst Monitor Bank 1",
        0x22 to "Catalyst Monitor Bank 2",
        0x31 to "EGR Monitor Bank 1",
        0x35 to "VVT Monitor Bank 1",
        0x3B to "EVAP Monitor (0.020\" Leak)",
        0x3C to "EVAP Monitor (0.040\" Leak)",
        0x3D to "EVAP Purge Flow Monitor",
        0x41 to "O2 Sensor Heater Bank 1 – S1",
        0x42 to "O2 Sensor Heater Bank 1 – S2",
        0xA1 to "Misfire Monitor (General)",
        0xA2 to "Misfire Cylinder 1 Data",
        0xA3 to "Misfire Cylinder 2 Data",
        0xA4 to "Misfire Cylinder 3 Data",
        0xA5 to "Misfire Cylinder 4 Data"
    )

    private val tidNames = mapOf(
        0x01 to "Rich to Lean Threshold Voltage",
        0x02 to "Lean to Rich Threshold Voltage",
        0x03 to "Low Sensor Voltage (Switch Time)",
        0x04 to "High Sensor Voltage (Switch Time)",
        0x05 to "Rich to Lean Switch Time",
        0x06 to "Lean to Rich Switch Time",
        0x07 to "Minimum Sensor Voltage",
        0x08 to "Maximum Sensor Voltage",
        0x09 to "Time Between Sensor Transitions",
        0x0A to "Sensor Period",
        0x0B to "EWMA Misfire Counts (Last 10 Cycles)",
        0x0C to "Misfire Counts (Current Cycle)",
        0x80 to "Manufacturer Specific Catalyst OSC",
        0x81 to "Manufacturer Specific Ratio",
        0x82 to "Manufacturer Specific Variance",
        0x85 to "VVT Phase Error Max"
    )

    fun lookup(code: String): DtcInfo {
        return codes[code.uppercase()] ?: DtcInfo(
            description = when (code.firstOrNull()) {
                'P' -> "Powertrain Trouble Code ($code) — Refer to OEM factory service manual."
                'C' -> "Chassis / ABS / Stability Trouble Code ($code)."
                'B' -> "Body / Cabin Electronics Trouble Code ($code)."
                'U' -> "Network / CAN Communication Trouble Code ($code)."
                else -> "Diagnostic Trouble Code ($code)."
            },
            severity = if (code.startsWith("P03") || code.startsWith("U0")) DtcSeverity.CRITICAL else DtcSeverity.WARNING,
            possibleCauses = "Check sensor wiring, connector oxidation, and related freeze-frame operating conditions."
        )
    }

    fun midName(mid: Int): String = midNames[mid] ?: "Monitor ID 0x${mid.toString(16).uppercase().padStart(2, '0')}"

    fun tidName(tid: Int): String = tidNames[tid] ?: "Test ID 0x${tid.toString(16).uppercase().padStart(2, '0')}"
}
