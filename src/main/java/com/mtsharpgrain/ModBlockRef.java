package com.mtsharpgrain;

/**
 * One non-air block recorded while a chunk mesh is built.
 * Coordinates are world block coordinates, not chunk-local.
 */
public record ModBlockRef(int x, int y, int z, int id) {}
