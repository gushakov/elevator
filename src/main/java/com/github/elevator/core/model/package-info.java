/**
 * The domain: what is true of an elevator and its floors, whichever use case is running. A
 * fact belongs here if it would still matter were the use case rewritten with different
 * steps. Aggregates are named once the interactions have shown which data changes
 * together: each then gets a sub-package holding the aggregate, its value objects and its
 * errors. Until then the types sit here.
 */
package com.github.elevator.core.model;
