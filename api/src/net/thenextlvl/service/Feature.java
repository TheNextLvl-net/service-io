package net.thenextlvl.service;

/**
 * Marks an interface that describes something only some providers can do.
 * <p>
 * A provider supports a feature by implementing its interface, and consumers look it up with
 * {@link FeatureHolder#getFeature(Class)} or {@link FeatureHolder#require(Class)}. A feature that is found works; there is no separate flag that could
 * disagree with the implementation.
 *
 * @since 3.0.0
 */
public interface Feature {
}
