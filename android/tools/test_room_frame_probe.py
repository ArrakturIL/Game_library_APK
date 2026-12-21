"""Exercise the existing capture protocol with mocked ADB transport."""
import importlib.util
import struct
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

SPEC=importlib.util.spec_from_file_location('room_probe',Path(__file__).with_name('room-frame-probe.py'))
probe=importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(probe)
READY='I/HomeRenderer( 1): First Filament frame shown; felt material=true\nI/HomeFilm( 1): fixture visible\n'
DONE='I/HomeFilm( 1): done\n'

class ProbeTests(unittest.TestCase):
    def test_waits_for_actual_tilt_ready(self):
        self.assertTrue(probe.frame_ready(READY,'neutral'))
        for k,n in [('left',1),('right',2),('down',3)]:
            self.assertEqual(probe.POSES[k],n)
            self.assertFalse(probe.frame_ready(READY,k))
            self.assertFalse(probe.frame_ready(READY+'I/Other(99): done\n',k))
            self.assertTrue(probe.frame_ready(READY+DONE,k))
        self.assertFalse(probe.frame_ready(DONE,'left'))

    def test_contact_ab_requires_the_correct_renderer_marker(self):
        on = 'I/HomeFilm( 1): cards-contact=on\n'
        off = 'I/HomeFilm( 2): cards-contact=off\n'
        self.assertFalse(probe.frame_ready(READY + DONE, 'down', 'on'))
        self.assertFalse(probe.frame_ready(READY + DONE + off, 'down', 'on'))
        self.assertFalse(probe.frame_ready(READY + DONE + on + off, 'down', 'off'))
        self.assertTrue(probe.frame_ready(READY + DONE + on, 'down', 'on'))
        self.assertTrue(probe.frame_ready(READY + DONE + off, 'down', 'off'))

    def test_pair_keeps_first_capture_if_second_fails(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)
            def shot(out, pose, contact):
                if contact == 'off':
                    raise RuntimeError('second screenshot failed')
                out.mkdir(parents=True)
                (out / f'room-{pose}.png').write_text(contact)
            with patch.object(probe, 'setup') as setup, patch.object(probe, 'launch', side_effect=shot) as launch:
                with self.assertRaisesRegex(RuntimeError, 'second screenshot'):
                    probe.main(path, 'down', cards_ab=True)
                setup.assert_called_once()
                self.assertEqual([call.args[1:] for call in launch.call_args_list], [('down','on'), ('down','off')])
            self.assertEqual((path / 'cards-on' / 'room-down.png').read_text(), 'on')

    def test_never_capture_before_done(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)
            log=path/'renderer.log'
            log.write_text(READY)
            with patch.object(probe,'adb') as adb, patch.object(probe.time,'monotonic',side_effect=[0,0,70]), patch.object(probe.time,'sleep'):
                with self.assertRaisesRegex(RuntimeError,'left'):
                    probe.capture(path,log,'left')
            adb.assert_not_called()

    def test_capture_named_pose_with_valid_header(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)
            log=path/'renderer.log'
            log.write_text(READY+DONE)
            frame=probe.PNG+struct.pack('>I',13)+b'IHDR'+struct.pack('>II',412,915)
            with patch.object(probe,'adb',return_value=frame), patch.object(probe.time,'sleep'):
                probe.capture(path,log,'left')
                self.assertEqual((path/'room-left.png').read_bytes(),frame)
                probe.capture(path,log)
                self.assertTrue((path/'room-neutral.png').exists())

    def test_rejects_wrong_resolution(self):
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)
            log=path/'renderer.log'
            log.write_text(READY+DONE)
            bad=probe.PNG+struct.pack('>I',13)+b'IHDR'+struct.pack('>II',720,1560)
            with patch.object(probe,'adb',return_value=bad), patch.object(probe.time,'sleep'):
                with self.assertRaisesRegex(RuntimeError,'resolution'):
                    probe.capture(path,log,'right')
            self.assertFalse((path/'room-right.png').exists())
