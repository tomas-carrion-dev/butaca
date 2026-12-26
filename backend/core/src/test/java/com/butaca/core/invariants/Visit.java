package com.butaca.core.invariants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.stream.Stream;

/**
 * What a buyer does the next time, decided from the seed before anything runs. What the others do, or how
 * long something takes, never changes it.
 *
 * @param newAccount the buyer comes back with another account, whose limit is untouched
 * @param newLimit the organizer changes the limit of the show just before
 */
record Visit(
        int show,
        boolean newAccount,
        Optional<Integer> newLimit,
        Places places,
        boolean repeatsTheHold,
        Ending ending,
        int pauseInMilliseconds) {

    private static final List<String> OPERATIONS = List.of("authorize", "capture", "void", "refund");
    private static final List<String> BEHAVIOURS = List.of("decline", "slow", "late", "lose_answer", "lose_request");
    private static final List<String> TOKENS = OPERATIONS.stream()
            .flatMap(operation -> BEHAVIOURS.stream().map(behaviour -> "tok_" + operation + "_" + behaviour))
            .toList();

    /** Nobody but a person can end these, because the provider refuses to return the money. */
    private static final List<String> DISPUTED = List.of("tok_void_decline", "tok_refund_decline");

    private static final int LARGEST_REQUEST = 3;
    private static final int LONGEST_DEADLINE = 300;
    private static final int LONGEST_PAUSE = 250;

    sealed interface Places {

        int quantity();

        record GeneralAdmission(int quantity) implements Places {}

        /** @param positions in the list of seats of the section */
        record Numbered(List<Integer> positions) implements Places {

            @Override
            public int quantity() {
                return positions.size();
            }
        }
    }

    /** Something that happens at the same time as the payment. */
    enum Rival {
        NONE,
        EXPIRY,
        RELEASE
    }

    sealed interface Ending {

        /**
         * @param repeated the same request several times at once, and another one with another key
         * @param deadlineInMilliseconds when the order stops waiting for its authorization, if not at the usual time
         * @param enters whether the buyer goes to the show with the tickets
         */
        record Pay(
                String token, boolean repeated, Rival rival, Optional<Integer> deadlineInMilliseconds, boolean enters)
                implements Ending {}

        record Release() implements Ending {}

        record LetExpire() implements Ending {}
    }

    /** @param show the one that is on sale at that moment */
    static Visit next(Random random, int show) {
        var ending = ending(random);
        return new Visit(
                isDisputed(ending) ? MarketShows.DISPUTES : show,
                random.nextInt(3) == 0,
                random.nextInt(12) == 0 ? Optional.of(1 + random.nextInt(MarketShows.LARGEST_LIMIT)) : Optional.empty(),
                needsARefund(ending) ? impossibleSeats(random) : places(random),
                random.nextInt(5) == 0,
                ending,
                random.nextInt(LONGEST_PAUSE));
    }

    private static Ending ending(Random random) {
        return switch (random.nextInt(10)) {
            case 0 -> new Ending.Release();
            case 1 -> new Ending.LetExpire();
            default -> random.nextInt(5) < 2 ? payment(random, "tok_ok") : payment(random, oneOf(TOKENS, random));
        };
    }

    private static Ending payment(Random random, String token) {
        // A void only happens after a deadline
        boolean needsADeadline = token.startsWith("tok_void");
        var deadline = needsADeadline || random.nextInt(3) == 0
                ? Optional.of(needsADeadline ? 0 : random.nextInt(LONGEST_DEADLINE))
                : Optional.<Integer>empty();
        return new Ending.Pay(token, random.nextInt(4) == 0, rival(random), deadline, random.nextInt(3) > 0);
    }

    private static Rival rival(Random random) {
        return switch (random.nextInt(10)) {
            case 0 -> Rival.EXPIRY;
            case 1 -> Rival.RELEASE;
            default -> Rival.NONE;
        };
    }

    private static boolean isDisputed(Ending ending) {
        return ending instanceof Ending.Pay pay && DISPUTED.contains(pay.token());
    }

    private static boolean needsARefund(Ending ending) {
        return ending instanceof Ending.Pay pay && pay.token().startsWith("tok_refund");
    }

    private static Places places(Random random) {
        int quantity = 1 + random.nextInt(LARGEST_REQUEST);
        return random.nextBoolean()
                ? new Places.GeneralAdmission(quantity)
                : new Places.Numbered(someOf(MarketShows.SEATS, quantity, random));
    }

    /** They already have a ticket of somebody else, so this order can only be refunded. */
    private static Places impossibleSeats(Random random) {
        return new Places.Numbered(someOf(MarketShows.IMPOSSIBLE_SEATS, 1, random));
    }

    private static List<Integer> someOf(int seats, int quantity, Random random) {
        var positions = new ArrayList<>(
                Stream.iterate(0, position -> position + 1).limit(seats).toList());
        Collections.shuffle(positions, random);
        return List.copyOf(positions.subList(0, quantity));
    }

    private static <T> T oneOf(List<T> options, Random random) {
        return options.get(random.nextInt(options.size()));
    }
}
