package com.pikselblok.pikselagent.motion;

/** A view direction in Minecraft degrees: yaw 0 = south (+Z), 90 = west; pitch -90 up, 90 down. */
public record AimRotation(double yaw, double pitch) {}
