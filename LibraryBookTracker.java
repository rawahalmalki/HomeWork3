import java.io.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class LibraryBookTracker {
    private static List<String> catalogList = new ArrayList<>();
    private static File catalogFile;
    private static int validRecords = 0;
    private static int searchResults = 0;
    private static int booksAdded = 0;
    private static int errorsEncountered = 0;

    public static void main(String[] args) {
        try {
            if (args.length < 2) {
                throw new InsufficientArgumentsException("Fewer than two command-line arguments provided.");
            }

            Thread fileThread = new Thread(new FileReaderTask(args[0]));
            fileThread.start();
            fileThread.join();

            Thread opThread = new Thread(new OperationAnalyzerTask(args[1]));
            opThread.start();
            opThread.join();

        } catch (InsufficientArgumentsException e) {
            System.out.println(e.getMessage());
        } catch (InterruptedException e) {
            System.out.println("Thread interrupted: " + e.getMessage());
        } finally {
            System.out.println();
            System.out.println("Number of valid records processed from the catalog file: " + validRecords);
            System.out.println("Number of search results: " + searchResults);
            System.out.println("Number of books added: " + booksAdded);
            System.out.println("Number of errors encountered: " + errorsEncountered);
            System.out.println("Thank you for using the Library Book Tracker.");
        }
    }

    static class FileReaderTask implements Runnable {
        private String filePath;
        public FileReaderTask(String filePath) { this.filePath = filePath; }

        @Override
        public void run() {
            try {
                if (!filePath.endsWith(".txt")) {
                    throw new InvalidFileNameException("First argument must be a .txt file.");
                }
                catalogFile = new File(filePath);
                if (!catalogFile.exists()) {
                    catalogFile.createNewFile();
                }
                catalogList = readAllBooks(catalogFile);
                validRecords = catalogList.size();
            } catch (InvalidFileNameException e) {
                errorsEncountered++;
                System.out.println(e.getMessage());
                logError(filePath, e);
            } catch (IOException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    static class OperationAnalyzerTask implements Runnable {
        private String input;
        public OperationAnalyzerTask(String input)
         { this.input = input; }

        @Override
        public void run() {
            try {
                if (input.contains(":")) {
                    String[] parts = input.split(":");
                    if (parts.length != 4) throw new MalformedBookEntryException("Book entry must contain exactly 4 fields.");

                    String title = parts[0].trim();
                    String author = parts[1].trim();
                    String ISBN = parts[2].trim();
                    String copiesStr = parts[3].trim();

                    if (title.isEmpty() || author.isEmpty()) throw new MalformedBookEntryException("Title and Author cannot be empty.");
                    if (!ISBN.matches("\\d{13}")) throw new InvalidISBNException("ISBN must be exactly 13 digits.");

                    int copies;
                    try {
                        copies = Integer.parseInt(copiesStr);
                        if (copies <= 0) throw new MalformedBookEntryException("Copies must be positive.");
                    } catch (NumberFormatException e) {
                        throw new MalformedBookEntryException("Copies must be numeric.");
                    }

                    catalogList.add(title + ":" + author + ":" + ISBN + ":" + copies);
                    Collections.sort(catalogList, (b1, b2) -> {
                        String t1 = b1.split(":")[0].toLowerCase();
                        String t2 = b2.split(":")[0].toLowerCase();
                        return t1.compareTo(t2);
                    });
                    writeAllBooks(catalogFile, catalogList);
                    booksAdded = 1;
                    System.out.println("\nBook Added Successfully:\n");
                    printHeader();
                    printBook(title, author, ISBN, String.valueOf(copies));

                } else {
                    boolean found = false;
                    int count = 0;
                    String[] foundData = null;

                    if (input.matches("\\d{13}")) {
                        try {
                            for (String line : catalogList) {
                                String[] parts = validateBook(line);
                                if (parts[2].equals(input)) {
                                    count++;
                                    foundData = parts;
                                }
                            }
                            if (count > 1) {
                                throw new DuplicateISBNException("Error: Multiple books found with the same ISBN: " + input);
                            }
                            if (count == 1) {
                                printHeader();
                                printBook(foundData[0], foundData[1], foundData[2], foundData[3]);
                                found = true;
                                searchResults = 1;
                            }
                        } catch (DuplicateISBNException e) {
                            errorsEncountered++;
                            System.out.println(e.getMessage());
                            logError( input, e);
                            return;
                        }
                    } else {
                        printHeader();
                        for (String line : catalogList) {
                            String[] parts = validateBook(line);
                            if (parts[0].toLowerCase().contains(input.toLowerCase())) {
                                printBook(parts[0], parts[1], parts[2], parts[3]);
                                found = true;
                                searchResults++;
                            }
                        }
                    }
                    if (!found && count != 1) System.out.println("No matching book found.");
                }
            } catch (InvalidISBNException e) {
                errorsEncountered++;
                 logError( input, e);}
                catch (MalformedBookEntryException e) {
                    errorsEncountered++;
                    logError( input, e);
                } catch (Exception e) {
                errorsEncountered++;}
            }
        }
    

    private static void logError(String offendingText, Exception e) {
    try {
        File errorFile;

        if (catalogFile != null && catalogFile.getParentFile() != null) {
            errorFile = new File(catalogFile.getParentFile(), "errors.log");
        } else {
            errorFile = new File("errors.log");
        }

        String timestamp = LocalDateTime.now()
                .format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);

        String message = (e.getMessage() != null) ? e.getMessage() : "No message";

        try (FileWriter writer = new FileWriter(errorFile, true)) {
            writer.write("[" + timestamp + "] "
                    + offendingText + " | "
                    + e.getClass().getSimpleName() + ": "
                    + message
                    + System.lineSeparator());
        }

    } catch (IOException ex) {
        System.out.println("Logging failed: " + ex.getMessage());
    }
}

    private static List<String> readAllBooks(File file) throws IOException {
        List<String> books = new ArrayList<>();
        Scanner scanner = new Scanner(file);
        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim();
            if (!line.isEmpty()) {
                try {
                    validateBook(line);
                    books.add(line);
                } catch (Exception e) {
                    logError( line, e);
                }
            }
        }
        scanner.close();
        return books;
    }

    private static void writeAllBooks(File file, List<String> books) throws IOException {
        FileWriter writer = new FileWriter(file, false);
        for (String book : books) {
            writer.write(book + "\n");
        }
        writer.close();
    }

    private static String[] validateBook(String line) throws MalformedBookEntryException, InvalidISBNException {
        String[] parts = line.split(":");
        if (parts.length != 4) throw new MalformedBookEntryException("Invalid book format.");
        if (!parts[2].matches("\\d{13}")) throw new InvalidISBNException("Stored ISBN invalid.");
        return parts;
    }

    private static void printHeader() {
        System.out.printf("%-25s %-20s %-15s %-6s%n", "Title", "Author", "ISBN", "Copies");
        System.out.println("----------------------------------------------------------------------");
    }

    private static void printBook(String title, String author, String ISBN, String copies) {
        System.out.printf("%-25s %-20s %-15s %-6s%n", title, author, ISBN, copies);
    }
}