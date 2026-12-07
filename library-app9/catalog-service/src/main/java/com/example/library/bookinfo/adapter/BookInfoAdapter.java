package com.example.library.bookinfo.adapter;

import com.example.library.bookinfo.AvailabilityLookup;
import com.example.library.bookinfo.PriceLookup;
import com.example.library.bookinfo.RatingLookup;

/** ЛР9 — адаптер, що реалізує всі три порти. Два варіанти: {@link HttpBookInfoAdapter} і {@link GrpcBookInfoAdapter}. */
public interface BookInfoAdapter extends RatingLookup, AvailabilityLookup, PriceLookup {
}
