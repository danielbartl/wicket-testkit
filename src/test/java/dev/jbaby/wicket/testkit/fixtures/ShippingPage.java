package dev.jbaby.wicket.testkit.fixtures;

import static java.util.stream.Collectors.joining;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.Check;
import org.apache.wicket.markup.html.form.CheckGroup;
import org.apache.wicket.markup.html.form.Form;
import org.apache.wicket.markup.html.form.Radio;
import org.apache.wicket.markup.html.form.RadioGroup;
import org.apache.wicket.markup.html.form.TextField;
import org.apache.wicket.markup.html.list.ListItem;
import org.apache.wicket.markup.html.list.ListView;
import org.apache.wicket.model.Model;
import org.apache.wicket.model.PropertyModel;

/// A form with a radio group and a check group, laid out as a page designer would:
///
/// ```
/// shipping        Form; submitting it sets result to "<speed> with <extras>", or "no speed"
///                 without a speed and "nothing" without extras
///   speed         RadioGroup
///     drone       Radio "drone", invisible
///     gift        RadioGroup of its own
///       wrapped   Radio "wrapped"
///     speeds      ListView of "standard", "express"
///       radio     Radio with the row's speed
///     night       Radio "night", disabled
///   extras        CheckGroup
///     tracking    Check "tracking"
///     insurance   Check "insurance"
///     signature   Check "signature", disabled
///   note          TextField
/// result          Label, "not submitted" at first
/// ```
///
/// `FormTester` counts every `Radio` below `speed`, so "express" is its radio number 3, though
/// it is the second one a user sees.
public class ShippingPage extends WebPage {

    String speed;
    String wrapping;
    Collection<String> extras = new ArrayList<>();
    String note;
    String result = "not submitted";

    public ShippingPage() {
        var shipping = new Form<Void>("shipping") {
            @Override
            protected void onSubmit() {
                result = (speed == null ? "no speed" : speed) + " with "
                    + (extras.isEmpty() ? "nothing" : extras.stream().sorted().collect(joining(", ")));
            }
        };

        var speedGroup = new RadioGroup<>("speed", PropertyModel.<String>of(this, "speed"));
        speedGroup.add(new Radio<>("drone", Model.of("drone")).setVisible(false));
        var gift = new RadioGroup<>("gift", PropertyModel.<String>of(this, "wrapping"));
        gift.add(new Radio<>("wrapped", Model.of("wrapped")));
        speedGroup.add(gift);
        speedGroup.add(new ListView<>("speeds", List.of("standard", "express")) {
            @Override
            protected void populateItem(ListItem<String> item) {
                item.add(new Radio<>("radio", item.getModel()));
            }
        });
        speedGroup.add(new Radio<>("night", Model.of("night")).setEnabled(false));
        shipping.add(speedGroup);

        var extrasGroup = new CheckGroup<>("extras", PropertyModel.<Collection<String>>of(this, "extras"));
        extrasGroup.add(new Check<>("tracking", Model.of("tracking")));
        extrasGroup.add(new Check<>("insurance", Model.of("insurance")));
        extrasGroup.add(new Check<>("signature", Model.of("signature")).setEnabled(false));
        shipping.add(extrasGroup);

        shipping.add(new TextField<>("note", PropertyModel.<String>of(this, "note")));
        add(shipping);
        add(new Label("result", PropertyModel.of(this, "result")));
    }
}
