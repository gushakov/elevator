/**
 * The domain: what is true of an elevator, its floors and its riders, whichever use case
 * is running. One sub-package per aggregate root, holding the aggregate, its value objects
 * and its errors. A fact belongs here if it would still matter were the use case rewritten
 * with different steps.
 */
package com.github.elevator.core.model;
