/**
 * The domain: what is true of an elevator and its floors, whichever use case is running. A
 * fact belongs here if it would still matter were the use case rewritten with different
 * steps. An aggregate is named once the interactions have shown which data changes
 * together: it then gets a sub-package holding the aggregate, its value objects and its
 * errors. What every aggregate shares sits here.
 */
package com.github.elevator.core.model;
