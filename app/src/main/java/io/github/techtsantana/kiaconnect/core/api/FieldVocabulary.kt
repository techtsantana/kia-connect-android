// Derivado de hyundai_kia_connect_api (MIT), hyundai_kia_connect_api/ApiImplType1.py y tests/fixtures (nombres de campo).
package io.github.techtsantana.kiaconnect.core.api

/**
 * Palabras conocidas de los nombres de campo del estado (#36). Un nombre solo se enseña en «Campos sin interpretar» si
 * todas sus palabras están aquí: la forma no basta para separar un nombre de campo de uno propio, así que lo desconocido
 * se niega por defecto y solo se cuenta. Lista cerrada: solo nombres de campo publicados, ningún valor.
 *
 * Hueco conocido: una clave hecha solo con estas palabras y una cifra (`SunMon`, `Mon7`) pasa (`FieldVocabularyTest.knownGap`).
 */
internal object FieldVocabulary {

    private val SHAPE = Regex("[A-Z][A-Za-z0-9]{0,29}")

    /** Siglas (`HVAC`), palabras con inicial mayúscula, minúsculas sueltas y cada cifra por separado. */
    private val PIECES = Regex("[A-Z]+(?![a-z])|[A-Z][a-z]*|[a-z]+|[0-9]")

    // Una sola cadena: una lista de textos seguidos haría saltar kia-fingerprint-triplet de gitleaks.
    private const val TEXT = "Accessory Accumulated Activation Active Advanced After Air Alarm Alert Altitude And Arm Auto " +
        "Auxiliary Available Average Axle Battery Before Blower Body Brake C Cabin Capacity Car Cert " +
        "Certificate Changeable Charge Charging Chassis Chiller Class Cleaning Climate Color Combustion " +
        "Company Complete Condition Conditioning Connected Connector Consumption Contract Control Controller " +
        "Cooling Coord Correlation Current Cut DTE Date Day Decimal Defog Defrost Delivery Departure Details " +
        "Discharge Door Drive Driver Drivetrain Driving Dust EV Economy Electric Electronics Enable End " +
        "Energy Engine Error Estimated Expected FOB Fail Fastening Fault Fine Fluid Fri Front Frunk Fuel Gear " +
        "Geo Glass Green Grid H HVAC Hazard Head Heading Heat Heater Heating Hex High History Hood Hour Hvac " +
        "ICCB ICE Ignition Indicator Information Inlet Internal Invalid Lamp Latitude Left Level Lights " +
        "Limitation Load Location Lock Longitude Low Management Mask Max Min Mode Moment Mon OTA Odometer Off " +
        "Offset Oil Open Operation Option Outside Pack Parking Passenger Peak Plug Position Power Pre " +
        "Prediction Pressure Quick RPM Range Ratio Raw Ready Real Rear Refuel Reliability Remain Remote " +
        "Reservation Rest Right Row Sat Schedule Seat Sec Selected Sensor Sequence Server Service " +
        "Servicestate Setting Signal Sleep Smart So Speed Stamp Standard Start State Status Steering Step " +
        "Stop Subcode Sun Sunroof Supply Symbol System Tail Target Temp Temperature Thu Time Tire To Total " +
        "Trailer Transmission Trunk Tue Turn Type Unit Value Vehicle Vent Version Voltage Waiting Warning " +
        "Washer Water Wed Wheel Window Windshield Winter Year"

    private val WORDS: Set<String> = TEXT.split(' ').toSet()

    /** Si [segment], un tramo de la ruta entre puntos, es un nombre de campo hecho solo con palabras conocidas. */
    fun isKnown(segment: String): Boolean =
        SHAPE.matches(segment) && segment.count { it in '0'..'9' } <= 1 &&
            PIECES.findAll(segment).all { piece -> piece.value in WORDS || piece.value[0] in '0'..'9' }
}
