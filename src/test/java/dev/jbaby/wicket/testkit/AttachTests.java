package dev.jbaby.wicket.testkit;

import static dev.jbaby.wicket.testkit.locator.Locator.byLabel;
import static dev.jbaby.wicket.testkit.locator.Locator.locate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.api.Named.named;

import dev.jbaby.wicket.testkit.fixtures.TicketFormPage;
import dev.jbaby.wicket.testkit.fixtures.TicketFormPage.Dropzone;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.apache.wicket.markup.html.WebMarkupContainer;
import org.apache.wicket.markup.html.basic.Label;
import org.apache.wicket.markup.html.form.upload.FileUploadField;
import org.apache.wicket.util.tester.WicketTester;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Named;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

/// Each test starts with the id of the requirement it proves.
/// The requirements live in this package's `package-info.java`.
/// The tests attach files in a rendered `TicketFormPage`, whose Javadoc shows its component tree
/// and how its `received` label reports the files the form received.
@DisplayName("R4 attach files to a form")
class AttachTests {

    WicketTester tester;
    WicketTestkit kit;

    @TempDir
    Path dir;
    Path sink;
    Path floor;

    @BeforeEach
    void renderTicketFormPage() throws IOException {
        tester = new WicketTester();
        kit = WicketTestkit.of(tester);
        tester.startPage(TicketFormPage.class);
        sink = Files.writeString(dir.resolve("sink.png"), "png!");
        floor = Files.writeString(dir.resolve("floor.jpg"), "jpeg!");
    }

    @AfterEach
    void destroyTester() {
        tester.destroy();
    }

    void assertReceived(String expected) {
        kit.assertLabel(locate(Label.class).withId("received"), expected);
    }

    @Test
    @DisplayName("R4.45 attach finds the file input of a library's field by its label and sends every file")
    void givenTheImagesField_whenAttachingTwoPhotosByItsLabel_thenTheFormReceivesBoth() {
        // given
        var form = kit.form("ticket");

        // when
        form.attach(byLabel("Images"), sink, floor).submit();

        // then
        assertReceived("images: sink.png image/png 4, images: floor.jpg image/jpeg 5");
    }

    @Test
    @DisplayName("R4.45 attach finds the file input inside the located component")
    void givenTheImagesDropzone_whenAttachingAPhotoToIt_thenTheFormReceivesIt() {
        // given
        var form = kit.form("ticket");

        // when
        form.attach(locate(Dropzone.class).withId("images"), sink).submit();

        // then
        assertReceived("images: sink.png image/png 4");
    }

    @Test
    @DisplayName("R4.22 attach takes the wicket:id of the component that holds the file input")
    void givenTheImagesDropzone_whenAttachingAPhotoByItsId_thenTheFormReceivesIt() {
        // given
        var form = kit.form("ticket");

        // when
        form.attach("images", sink).submit();

        // then
        assertReceived("images: sink.png image/png 4");
    }

    @Test
    @DisplayName("R4.45 attaching again keeps the files attached before")
    void givenAPhotoAttachedToTheInvoiceField_whenAttachingAnother_thenTheFormReceivesBoth() {
        // given
        var form = kit.form("ticket").attach("invoice", sink);

        // when
        form.attach("invoice", floor).submit();

        // then
        assertReceived("invoice: sink.png image/png 4, invoice: floor.jpg image/jpeg 5");
    }

    @Test
    @DisplayName("R4.45 attach sends several files to a MultiFileUploadField")
    void givenTheExtrasField_whenAttachingTwoFiles_thenTheFormReceivesBoth() {
        // given
        var form = kit.form("ticket");

        // when
        form.attach("extras", sink, floor).submit();

        // then
        // in any order: the mock request keeps one input per file, in a hash map
        assertThat(kit.texts(locate(Label.class).withId("received")).get(0).split(", "))
            .containsExactlyInAnyOrder("extras: sink.png image/png 4", "extras: floor.jpg image/jpeg 5");
    }

    @Test
    @DisplayName("R4.46 attach sends a file with the content type given")
    void givenAPhotoOfAnInvoice_whenAttachingItAsAPdf_thenTheFormReceivesItAsAPdf() {
        // given
        var form = kit.form("ticket");

        // when
        form.attach(byLabel("Invoice"), sink, "application/pdf").submit();

        // then
        assertReceived("invoice: sink.png application/pdf 4");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"photo.webp, image/webp", "SCAN.PDF, application/pdf", "notes.txt, text/plain",
        "photo.heic, application/octet-stream", "README, application/octet-stream"})
    @DisplayName("R4.46 without a content type, attach takes the one the JDK's file name map gives")
    void givenAFileName_whenAttachingTheFile_thenTheFormReceivesItWithTheTypeOfItsName(String name, String type)
            throws IOException {
        // given
        var file = Files.writeString(dir.resolve(name), "data");
        var form = kit.form("ticket");

        // when
        form.attach("invoice", file).submit();

        // then
        assertReceived("invoice: " + name + " " + type + " 4");
    }

    @Test
    @DisplayName("R4.47 a component without a file upload field fails with a message that says so")
    void givenTheTitleField_whenAttachingAPhotoToIt_thenTheFailureSaysItHasNoFileUploadField() {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> form.attach(byLabel("Title"), sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
            "a FormComponent with label \"Title\" (at ticket:title): the component has no file upload field;"
                + " attach works on a FileUploadField or a MultiFileUploadField, or a component that contains one");
    }

    @Test
    @DisplayName("R4.47 a component with several file upload fields fails with their paths")
    void givenTheGallery_whenAttachingAPhotoToIt_thenTheFailureListsItsTwoFields() {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> form.attach(locate(WebMarkupContainer.class).withId("gallery"), sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
            "a WebMarkupContainer with id \"gallery\" (at ticket:gallery): the component contains 2 file upload"
                + " fields: ticket:gallery:front, ticket:gallery:back");
    }

    @Test
    @DisplayName("R4.48 a disabled file upload field inside the located component fails with its path")
    void givenTheArchiveWithADisabledInput_whenAttachingToIt_thenTheFailureSaysTheFieldIsNotEnabled() {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> form.attach("archive", sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
            "a Dropzone with id \"archive\" (at ticket:archive): the file upload field (at ticket:archive:input)"
                + " is not enabled in hierarchy");
    }

    @Test
    @DisplayName("R4.48 a hidden file upload field inside the located component fails with its path")
    void givenADropzoneWithAHiddenInput_whenAttachingToIt_thenTheFailureSaysTheFieldIsNotVisible() {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> form.attach("hidden", sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessage(
            "a Dropzone with id \"hidden\" (at ticket:hidden): the file upload field (at ticket:hidden:input)"
                + " is not visible in hierarchy");
    }

    @Test
    @DisplayName("R4.8 attach to a disabled file upload field fails with a message that says so")
    void givenTheDisabledScanField_whenAttachingToIt_thenTheFailureSaysItIsNotEnabled() {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> form.attach(locate(FileUploadField.class).withId("scan"), sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class)
            .hasMessage("a FileUploadField with id \"scan\" (at ticket:scan): the component is not enabled in hierarchy");
    }

    @Test
    @DisplayName("R7.3 attach to a hidden file upload field fails with a message that says so")
    void givenTheHiddenInput_whenAttachingToIt_thenTheFailureSaysItIsNotVisible() {
        // given
        var form = kit.form("ticket");
        var input = locate(FileUploadField.class).withId("input").inside(locate(Dropzone.class).withId("hidden"));

        // when
        var failure = catchThrowable(() -> form.attach(input, sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessageEndingWith(
            "(at ticket:hidden:input): the component is not visible in hierarchy");
    }

    @Test
    @DisplayName("R4.10 attach on a helper from before the last request fails")
    void givenAHelperFromBeforeASubmit_whenAttachingAFile_thenTheFailureSaysToCallFormAgain() {
        // given
        var form = kit.form("ticket");
        form.submit();

        // when
        var failure = catchThrowable(() -> form.attach("invoice", sink));

        // then
        assertThat(failure).isExactlyInstanceOf(AssertionError.class).hasMessageEndingWith(
            "the tester has handled a request since this form helper was created; call form again");
    }

    static Stream<Named<Consumer<FormHelper>>> mistakenFiles() {
        var missing = Path.of("no-such-file.png");
        return Stream.of(
            named("no files", form -> form.attach("invoice")),
            named("a file that doesn't exist", form -> form.attach("invoice", missing)),
            named("a directory", form -> form.attach("invoice", Path.of("."))),
            named("a blank content type", form -> form.attach("invoice", missing, " ")));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mistakenFiles")
    @DisplayName("R4.49 a mistake in the files fails with an IllegalArgumentException")
    void givenAMistakeInTheFiles_whenAttaching_thenAnIllegalArgumentExceptionIsThrown(Consumer<FormHelper> attach) {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> attach.accept(form));

        // then
        assertThat(failure).isExactlyInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("R4.49 a missing file is named, and no file is attached before it")
    void givenAPhotoAndAMissingFile_whenAttachingBoth_thenTheMissingOneIsNamedAndNothingIsAttached() {
        // given
        var form = kit.form("ticket");
        var missing = dir.resolve("missing.png");

        // when
        var failure = catchThrowable(() -> form.attach("invoice", sink, missing));

        // then
        assertThat(failure).isExactlyInstanceOf(IllegalArgumentException.class).hasMessageContaining(missing.toString());
        assertThat(tester.getRequest().hasUploadedFiles()).isFalse();
    }

    static Stream<Named<Consumer<FormHelper>>> callsWithNull() {
        return Stream.of(
            named("attach(null locator, files)", form -> form.attach((dev.jbaby.wicket.testkit.locator.Locator<?>) null, Path.of("a.png"))),
            named("attach(null id, files)", form -> form.attach((String) null, Path.of("a.png"))),
            named("attach(field, null files)", form -> form.attach("invoice", (Path[]) null)),
            named("attach(field, null file among files)", form -> form.attach("invoice", Path.of("a.png"), null)),
            named("attach(field, null file, type)", form -> form.attach("invoice", (Path) null, "image/png")),
            named("attach(field, file, null type)", form -> form.attach("invoice", Path.of("a.png"), (String) null)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("callsWithNull")
    @DisplayName("R1.4 a null argument to attach throws a NullPointerException")
    void givenANullArgument_whenAttaching_thenANullPointerExceptionIsThrown(Consumer<FormHelper> attach) {
        // given
        var form = kit.form("ticket");

        // when
        var failure = catchThrowable(() -> attach.accept(form));

        // then
        assertThat(failure).isInstanceOf(NullPointerException.class);
    }
}
