package com.garden.weather.wind;

/** Takes wind states synced from the server. Called on the network thread. */
public interface WindStateReceiver {

    void receive(int dimension, WindState state);
}
