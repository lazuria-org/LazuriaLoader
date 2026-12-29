package lazuria.tests.accept.guest.together.evening;

/** What two guests build of one mod in an evening, and what of it still works once the host was started again. */
interface Leg {
    String name();

    void build(Workshop w);

    void again(Workshop w);

    /** What the builder made or bought here and needs in its pack once the host started again. */
    default String[] keeps() {
        return new String[0];
    }
}
