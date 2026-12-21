package com.example.ui.components

import com.google.android.gms.maps.model.MapStyleOptions

/** The Google map in its night colours; null in daytime keeps the standard look. */
fun googleMapStyle(dark: Boolean): MapStyleOptions? = if (dark) MapStyleOptions(NIGHT_JSON) else null

private const val NIGHT_JSON = """[
{"elementType":"geometry","stylers":[{"color":"#1d2430"}]},
{"elementType":"labels.text.fill","stylers":[{"color":"#9aa7b8"}]},
{"elementType":"labels.text.stroke","stylers":[{"color":"#1d2430"}]},
{"featureType":"administrative","elementType":"geometry","stylers":[{"color":"#3a4556"}]},
{"featureType":"landscape","elementType":"geometry","stylers":[{"color":"#1a212c"}]},
{"featureType":"poi","elementType":"geometry","stylers":[{"color":"#222b38"}]},
{"featureType":"poi.park","elementType":"geometry","stylers":[{"color":"#17302a"}]},
{"featureType":"poi.park","elementType":"labels.text.fill","stylers":[{"color":"#5f8f7b"}]},
{"featureType":"road","elementType":"geometry","stylers":[{"color":"#2f3a4d"}]},
{"featureType":"road","elementType":"geometry.stroke","stylers":[{"color":"#1d2430"}]},
{"featureType":"road","elementType":"labels.text.fill","stylers":[{"color":"#8d9bb0"}]},
{"featureType":"road.highway","elementType":"geometry","stylers":[{"color":"#40506a"}]},
{"featureType":"transit","elementType":"geometry","stylers":[{"color":"#263040"}]},
{"featureType":"water","elementType":"geometry","stylers":[{"color":"#0f1a2b"}]},
{"featureType":"water","elementType":"labels.text.fill","stylers":[{"color":"#4e6a8c"}]}
]"""
