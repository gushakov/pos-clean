/**
 * Point of sale for a retail store: the goals a Cashier and a Manager pursue at the
 * checkout, after Craig Larman's NextGen POS case study. One sub-package per summary
 * goal, and one per subcase: a procedure several interactions open with, which presents
 * its own refusals. A package is a subcase's when it holds a class named
 * {@code *Subcase}; a use case may depend on such a package and on no other.
 */
package com.github.posclean.core.usecase;
