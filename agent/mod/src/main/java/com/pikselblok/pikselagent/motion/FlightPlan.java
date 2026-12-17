package com.pikselblok.pikselagent.motion;

import java.util.List;

/**
 * Result of a flight search: waypoints after the start (straight runs collapsed to their ends), whether the last one
 * is within tolerance of the goal, and why the search stopped (reached, node_limit, time_budget, exhausted).
 */
public record FlightPlan(List<FlightWaypoint> waypoints, boolean reachesGoal, String outcome, int expandedNodes,
        double endDistanceToGoal) {}
