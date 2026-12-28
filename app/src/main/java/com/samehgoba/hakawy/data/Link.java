package com.samehgoba.hakawy.data;

/** A saved link that the app hands off instead of playing, such as a YouTube video. */
public class Link {
    public long id;
    public String url;
    public String title;
    public String thumb;
    public String kind;
    public boolean alreadyThere;
}
