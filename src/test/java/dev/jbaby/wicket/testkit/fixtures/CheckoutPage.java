package dev.jbaby.wicket.testkit.fixtures;

import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.WebPage;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.repeater.RepeatingView;

/// A page where locators often find more than one match:
///
/// ```
/// status          Label "Open"
/// dialog          Dialog, invisible
///   content       container
///     status      Label "Closed"
/// billing         Address
///   street        Label "1 Main Street"
/// shipping        Address
///   street        Label "2 Side Street"
/// addressBook     RepeatingView
///   1             container
///     home        Address
///       city      Label "Vienna"
///   2             container
///     work        Address
///       city      Label "Graz"
/// box             container
///   box           container
///     note        Label "Fragile"
/// gift            container
///   box           container
///     note        Label "Happy birthday"
/// ```
///
/// The tests only build it: the locator needs its component tree, not its markup.
public class CheckoutPage extends WebPage {

    /// A dialog, as a component library would have it.
    public static class Dialog extends WebMarkupContainer {

        public Dialog(String id) {
            super(id);
        }
    }

    /// The panel for an address, as an application would have it.
    public static class Address extends WebMarkupContainer {

        public Address(String id) {
            super(id);
        }
    }

    public CheckoutPage() {
        add(new Label("status", "Open"));

        var dialog = new Dialog("dialog");
        dialog.setVisible(false);
        dialog.add(new WebMarkupContainer("content").add(new Label("status", "Closed")));
        add(dialog);

        add(new Address("billing").add(new Label("street", "1 Main Street")));
        add(new Address("shipping").add(new Label("street", "2 Side Street")));

        var addressBook = new RepeatingView("addressBook");
        addressBook.add(new WebMarkupContainer("1").add(new Address("home").add(new Label("city", "Vienna"))));
        addressBook.add(new WebMarkupContainer("2").add(new Address("work").add(new Label("city", "Graz"))));
        add(addressBook);

        add(new WebMarkupContainer("box").add(new WebMarkupContainer("box").add(new Label("note", "Fragile"))));
        add(new WebMarkupContainer("gift").add(new WebMarkupContainer("box").add(new Label("note", "Happy birthday"))));
    }
}
