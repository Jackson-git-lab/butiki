package ci.butiki.payments.account;

import ci.butiki.payments.jeko.ActivityCategory;
import ci.butiki.payments.jeko.City;
import java.util.List;

/** Listes du formulaire, avec les identifiants que Jèko attend. */
record PaymentAccountOptions(List<City> cities, List<ActivityCategory> categories) {}
