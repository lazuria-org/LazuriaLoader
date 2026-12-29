package lazuria.api;

/** An adapter can narrow a recipe in place without taking ownership or recording its removal. */
public interface RecipeWrapper {
    Object original();
}
