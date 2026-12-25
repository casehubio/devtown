package io.casehub.devtown.review.narrative;

import io.casehub.agency.perception.narrative.DecisionSignal;
import io.casehub.agency.summarisation.EventStreamBus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

@ApplicationScoped
public class NarrativeBeans {

    @Produces
    @Singleton
    EventStreamBus<DecisionSignal> decisionSignalBus() {
        return new EventStreamBus<>();
    }
}
